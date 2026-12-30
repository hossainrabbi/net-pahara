package com.shieldnet.firewall.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.shieldnet.firewall.R
import com.shieldnet.firewall.ui.components.LanguageToggleButton
import com.shieldnet.firewall.ui.viewmodel.ChangePinResult
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen parent PIN setup and lock screen. Keys shrink on short screens, and in landscape the
 * keypad moves next to the text.
 */
@Composable
fun PinLockScreen(
    isPinConfigured: Boolean,
    configuredPinLength: Int,
    canUseBiometric: Boolean,
    onToggleLanguage: () -> Unit,
    onCreateInitialPin: (String) -> Boolean,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    lockoutRemainingMillis: () -> Long,
    externalErrorMessage: String? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val shakeOffset = remember { Animatable(0f) }

    // Setup step: 0 = create PIN, 1 = confirm PIN
    var setupStep by rememberSaveable { mutableIntStateOf(0) }
    var chosenSetupLength by rememberSaveable { mutableIntStateOf(4) }
    var firstSetupPin by rememberSaveable { mutableStateOf("") }
    var enteredPin by rememberSaveable { mutableStateOf("") }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    var failedTries by remember { mutableIntStateOf(0) }
    val lockoutMillis = rememberLockoutMillis(failedTries, lockoutRemainingMillis)
    val isLockedOut = isPinConfigured && lockoutMillis > 0L
    val shownError = if (isLockedOut) lockoutMessage(lockoutMillis) else errorMessage

    LaunchedEffect(externalErrorMessage) {
        if (!externalErrorMessage.isNullOrBlank()) {
            errorMessage = externalErrorMessage
        }
    }

    LaunchedEffect(isPinConfigured, canUseBiometric) {
        if (isPinConfigured && canUseBiometric) {
            onRequestBiometric()
        }
    }

    fun triggerErrorShake(message: String) {
        errorMessage = message
        enteredPin = ""
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        coroutineScope.launch {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 420
                    (-22f) at 60
                    22f at 130
                    (-16f) at 200
                    16f at 270
                    (-8f) at 340
                    0f at 420
                }
            )
        }
    }

    val activeTargetLength = when {
        !isPinConfigured && setupStep == 0 -> chosenSetupLength.coerceIn(4, 6)
        !isPinConfigured -> firstSetupPin.length.coerceIn(4, 6)
        else -> configuredPinLength.coerceIn(4, 6)
    }

    fun handleSubmitPin(candidate: String) {
        if (!isPinConfigured) {
            if (candidate.length !in 4..6) {
                triggerErrorShake(context.getString(R.string.lock_err_len))
                return
            }
            if (setupStep == 0) {
                firstSetupPin = candidate
                enteredPin = ""
                errorMessage = null
                setupStep = 1
            } else {
                if (candidate != firstSetupPin) {
                    firstSetupPin = ""
                    setupStep = 0
                    triggerErrorShake(context.getString(R.string.lock_err_mismatch))
                } else {
                    val created = onCreateInitialPin(candidate)
                    if (!created) {
                        triggerErrorShake(context.getString(R.string.lock_err_save))
                    }
                }
            }
        } else {
            val unlocked = onVerifyPin(candidate)
            if (!unlocked) {
                failedTries++
                triggerErrorShake(context.getString(R.string.lock_err_wrong))
            } else {
                enteredPin = ""
                errorMessage = null
            }
        }
    }

    fun onDigitPressed(digit: Char) {
        if (!isLockedOut && enteredPin.length < activeTargetLength) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val updated = enteredPin + digit
            enteredPin = updated
            errorMessage = null

            if (updated.length == activeTargetLength) {
                handleSubmitPin(updated)
            }
        }
    }

    val titleText = when {
        !isPinConfigured && setupStep == 0 -> stringResource(R.string.lock_create_title)
        !isPinConfigured -> stringResource(R.string.lock_confirm_title)
        else -> stringResource(R.string.lock_enter_title)
    }

    val subtitleText = when {
        !isPinConfigured && setupStep == 0 -> stringResource(R.string.lock_create_desc)
        !isPinConfigured -> stringResource(R.string.lock_confirm_desc, firstSetupPin.length)
        else -> stringResource(R.string.lock_enter_desc, activeTargetLength)
    }

    val header: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_shield_notification),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(60.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (!isPinConfigured && setupStep == 0) {
                Spacer(modifier = Modifier.height(12.dp))
                PinLengthChips(
                    selectedLength = chosenSetupLength,
                    onSelect = {
                        chosenSetupLength = it
                        enteredPin = ""
                        errorMessage = null
                    }
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
            PinDotsIndicator(
                enteredLength = enteredPin.length,
                totalDots = activeTargetLength,
                hasError = shownError != null,
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
            )
            Spacer(modifier = Modifier.height(10.dp))
            PinErrorText(shownError)
        }
    }

    val keypad: @Composable (Dp) -> Unit = { keySize ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NumericPinKeypad(
                keySize = keySize,
                isEnabled = !isLockedOut,
                showBiometricKey = isPinConfigured && canUseBiometric,
                onDigitClick = ::onDigitPressed,
                onBackspaceClick = {
                    if (enteredPin.isNotEmpty()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        enteredPin = enteredPin.dropLast(1)
                        errorMessage = null
                    }
                },
                onBiometricClick = onRequestBiometric
            )
            if (!isPinConfigured && setupStep == 1) {
                TextButton(
                    onClick = {
                        setupStep = 0
                        firstSetupPin = ""
                        enteredPin = ""
                        errorMessage = null
                    }
                ) {
                    Text(stringResource(R.string.lock_start_over))
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.safeDrawingPadding()) {
            val isWide = maxWidth > maxHeight
            val keySize = if (isWide) {
                ((maxHeight - 72.dp) / 4).coerceIn(44.dp, 76.dp)
            } else {
                ((maxHeight - 420.dp) / 4).coerceIn(50.dp, 76.dp)
            }

            if (isWide) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                    ) { header() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                    ) { keypad(keySize) }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = this@BoxWithConstraints.maxHeight)
                        .padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 12.dp)
                ) {
                    header()
                    keypad(keySize)
                }
            }
            LanguageToggleButton(
                onToggleLanguage = onToggleLanguage,
                modifier = Modifier
                    .align(if (isWide) Alignment.TopStart else Alignment.TopEnd)
                    .padding(horizontal = 8.dp)
            )
        }
    }
}

/** Remaining lockout, counted down while the caller is shown. Re-read when [failedTries] changes. */
@Composable
private fun rememberLockoutMillis(failedTries: Int, remainingMillis: () -> Long): Long {
    var remaining by remember { mutableLongStateOf(remainingMillis()) }
    LaunchedEffect(failedTries) {
        remaining = remainingMillis()
        while (remaining > 0L) {
            delay(250L)
            remaining = remainingMillis()
        }
    }
    return remaining
}

@Composable
private fun lockoutMessage(remainingMillis: Long): String {
    val seconds = (remainingMillis + 999L) / 1_000L
    return stringResource(
        R.string.lock_wait,
        String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
    )
}

/** Always takes one line, so the keypad does not move when a message appears. */
@Composable
private fun PinErrorText(message: String?) {
    Text(
        text = message.orEmpty(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinLengthChips(selectedLength: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        for (length in 4..6) {
            FilterChip(
                selected = selectedLength == length,
                onClick = { onSelect(length) },
                label = { Text(stringResource(R.string.pin_len_option, length)) }
            )
        }
    }
}

@Composable
fun PinDotsIndicator(
    enteredLength: Int,
    totalDots: Int,
    hasError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val progress = stringResource(R.string.cd_pin_progress, enteredLength, totalDots)
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.semantics { contentDescription = progress }
    ) {
        for (index in 0 until totalDots) {
            val isFilled = index < enteredLength
            val dotColor = when {
                hasError -> MaterialTheme.colorScheme.error
                isFilled -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val borderColor = when {
                hasError -> MaterialTheme.colorScheme.error
                isFilled -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline
            }

            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
            )
        }
    }
}

@Composable
private fun NumericPinKeypad(
    showBiometricKey: Boolean,
    onDigitClick: (Char) -> Unit,
    onBackspaceClick: () -> Unit,
    onBiometricClick: () -> Unit,
    keySize: Dp = 58.dp,
    isEnabled: Boolean = true
) {
    val rowSpacing = keySize * 0.17f
    val columnSpacing = keySize * 0.33f
    val iconSize = keySize * 0.4f
    val digitStyle = if (keySize < 64.dp) {
        MaterialTheme.typography.titleLarge
    } else {
        MaterialTheme.typography.headlineMedium
    }

    @Composable
    fun DigitKey(digit: Char) {
        KeypadKey(keySize, isEnabled, onClick = { onDigitClick(digit) }) {
            Text(digit.toString(), style = digitStyle, fontWeight = FontWeight.Medium)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(rowSpacing)) {
        for (row in listOf("123", "456", "789")) {
            Row(horizontalArrangement = Arrangement.spacedBy(columnSpacing)) {
                for (digit in row) DigitKey(digit)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(columnSpacing)) {
            if (showBiometricKey) {
                KeypadKey(keySize, isEnabled = true, isPlain = true, onClick = onBiometricClick) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = stringResource(R.string.cd_biometric),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(iconSize)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(keySize))
            }
            DigitKey('0')
            KeypadKey(keySize, isEnabled, isPlain = true, onClick = onBackspaceClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = stringResource(R.string.cd_backspace),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

@Composable
private fun KeypadKey(
    size: Dp,
    isEnabled: Boolean,
    onClick: () -> Unit,
    isPlain: Boolean = false,
    content: @Composable () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .alpha(if (isEnabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(if (isPlain) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
    ) {
        content()
    }
}

/**
 * Modal Parent PIN verification dialog required before pausing protection or disabling anti-delete.
 */
@Composable
fun PinVerificationDialog(
    title: String,
    message: String,
    expectedPinLength: Int,
    canUseBiometric: Boolean,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: (() -> Unit)?,
    lockoutRemainingMillis: () -> Long,
    onConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val maxDigits = expectedPinLength.coerceIn(4, 6)
    var failedTries by remember { mutableIntStateOf(0) }
    val lockoutMillis = rememberLockoutMillis(failedTries, lockoutRemainingMillis)
    val shownError = if (lockoutMillis > 0L) lockoutMessage(lockoutMillis) else errorText

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                PinDotsIndicator(
                    enteredLength = enteredPin.length,
                    totalDots = maxDigits,
                    hasError = shownError != null
                )

                Spacer(modifier = Modifier.height(8.dp))
                PinErrorText(shownError)

                Spacer(modifier = Modifier.height(10.dp))

                NumericPinKeypad(
                    showBiometricKey = canUseBiometric && onRequestBiometric != null,
                    isEnabled = lockoutMillis == 0L,
                    onDigitClick = { digit ->
                        if (enteredPin.length < maxDigits) {
                            val next = enteredPin + digit
                            enteredPin = next
                            errorText = null
                            if (next.length == maxDigits) {
                                if (onVerifyPin(next)) {
                                    onConfirmed()
                                } else {
                                    failedTries++
                                    enteredPin = ""
                                    errorText = context.getString(R.string.lock_err_wrong)
                                }
                            }
                        }
                    },
                    onBackspaceClick = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorText = null
                        }
                    },
                    onBiometricClick = { onRequestBiometric?.invoke() }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}

/**
 * Dialog for changing the Parent PIN from Parental Settings (verifies current PIN first).
 */
@Composable
fun ChangePinDialog(
    currentPinLength: Int,
    onVerifyCurrentPin: (String) -> Boolean,
    onChangePin: (currentPin: String, newPin: String) -> ChangePinResult,
    lockoutRemainingMillis: () -> Long,
    onDismiss: () -> Unit,
    onPinChangedSuccess: () -> Unit
) {
    val context = LocalContext.current
    // Steps: 0 = verify current PIN, 1 = enter new PIN, 2 = confirm new PIN
    var step by remember { mutableIntStateOf(0) }
    var newPinLength by remember { mutableIntStateOf(currentPinLength.coerceIn(4, 6)) }
    var verifiedCurrentPin by remember { mutableStateOf("") }
    var draftNewPin by remember { mutableStateOf("") }
    var enteredPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var failedTries by remember { mutableIntStateOf(0) }
    val lockoutMillis = rememberLockoutMillis(failedTries, lockoutRemainingMillis)
    val shownError = if (lockoutMillis > 0L) lockoutMessage(lockoutMillis) else errorText

    val stepTitle = when (step) {
        0 -> stringResource(R.string.cp_verify)
        1 -> stringResource(R.string.cp_new)
        else -> stringResource(R.string.cp_confirm)
    }

    val stepSubtitle = when (step) {
        0 -> stringResource(R.string.cp_verify_desc)
        1 -> stringResource(R.string.cp_new_desc)
        else -> stringResource(R.string.cp_confirm_desc, draftNewPin.length)
    }

    val dotsCount = when (step) {
        0 -> currentPinLength.coerceIn(4, 6)
        1 -> newPinLength.coerceIn(4, 6)
        else -> draftNewPin.length.coerceIn(4, 6)
    }

    fun submitStep(candidate: String) {
        when (step) {
            0 -> {
                if (onVerifyCurrentPin(candidate)) {
                    verifiedCurrentPin = candidate
                    enteredPin = ""
                    errorText = null
                    step = 1
                } else {
                    failedTries++
                    enteredPin = ""
                    errorText = context.getString(R.string.cp_err_current)
                }
            }
            1 -> {
                draftNewPin = candidate
                enteredPin = ""
                errorText = null
                step = 2
            }
            2 -> {
                if (candidate != draftNewPin) {
                    enteredPin = ""
                    draftNewPin = ""
                    step = 1
                    errorText = context.getString(R.string.cp_err_mismatch)
                } else {
                    when (onChangePin(verifiedCurrentPin, candidate)) {
                        ChangePinResult.SUCCESS -> onPinChangedSuccess()
                        ChangePinResult.WRONG_CURRENT_PIN -> {
                            step = 0
                            enteredPin = ""
                            errorText = context.getString(R.string.cp_err_current)
                        }
                        ChangePinResult.INVALID_NEW_PIN -> {
                            step = 1
                            enteredPin = ""
                            errorText = context.getString(R.string.cp_err_invalid)
                        }
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stepTitle,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stepSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (step == 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PinLengthChips(
                        selectedLength = newPinLength,
                        onSelect = {
                            newPinLength = it
                            enteredPin = ""
                            errorText = null
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                PinDotsIndicator(
                    enteredLength = enteredPin.length,
                    totalDots = dotsCount,
                    hasError = shownError != null
                )

                Spacer(modifier = Modifier.height(8.dp))
                PinErrorText(shownError)

                Spacer(modifier = Modifier.height(8.dp))

                NumericPinKeypad(
                    showBiometricKey = false,
                    isEnabled = lockoutMillis == 0L,
                    onDigitClick = { digit ->
                        if (enteredPin.length < dotsCount) {
                            val next = enteredPin + digit
                            enteredPin = next
                            errorText = null
                            if (next.length == dotsCount) {
                                submitStep(next)
                            }
                        }
                    },
                    onBackspaceClick = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorText = null
                        }
                    },
                    onBiometricClick = {}
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}
