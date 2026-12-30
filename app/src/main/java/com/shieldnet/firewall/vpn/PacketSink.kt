package com.shieldnet.firewall.vpn

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import java.io.Closeable
import java.io.FileDescriptor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reads and discards every packet the blocked apps send into the TUN interface.
 *
 * The reader thread owns [tun] and is the only one to close it. A wake pipe lets [close] end a
 * pending wait at once; closing the descriptor under a blocked read would leave the interface up
 * (and the apps blocked) until the next packet arrived.
 */
class PacketSink(private val tun: ParcelFileDescriptor) : Closeable {

    private val closed = AtomicBoolean(false)
    private val wakeRead: FileDescriptor
    private val wakeWrite: FileDescriptor

    init {
        val pipe = Os.pipe()
        wakeRead = pipe[0]
        wakeWrite = pipe[1]
        Thread(::drain, "vpn-packet-sink").start()
    }

    private fun drain() {
        val buffer = ByteArray(PACKET_BUFFER_SIZE)
        val tunPoll = StructPollfd().apply {
            fd = tun.fileDescriptor
            events = OsConstants.POLLIN.toShort()
        }
        val wakePoll = StructPollfd().apply {
            fd = wakeRead
            events = OsConstants.POLLIN.toShort()
        }
        try {
            while (!closed.get()) {
                try {
                    Os.poll(arrayOf(tunPoll, wakePoll), -1)
                    if (wakePoll.revents.toInt() != 0) break
                    val ready = tunPoll.revents.toInt()
                    if (ready and OsConstants.POLLIN != 0) {
                        Os.read(tun.fileDescriptor, buffer, 0, buffer.size)
                    } else if (ready != 0) {
                        break
                    }
                } catch (e: ErrnoException) {
                    if (e.errno != OsConstants.EAGAIN && e.errno != OsConstants.EINTR) throw e
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Packet sink stopped", e)
        } finally {
            runCatching { tun.close() }
            runCatching { Os.close(wakeRead) }
        }
    }

    /** Closing the write end raises POLLHUP on the read end, which wakes the reader. */
    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { Os.close(wakeWrite) }
        }
    }

    private companion object {
        const val TAG = "PacketSink"
        const val PACKET_BUFFER_SIZE = 32_767
    }
}
