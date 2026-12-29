package com.example.ui.screens

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.DeviceSettingsHelper
import com.example.core.KeypadAlignment
import com.example.core.LockScreenStyle
import com.example.core.LockStore
import com.example.core.PinSecurityManager
import com.example.ui.components.OneUiAssetBadge
import com.example.ui.components.OneUiPinKeypad
import com.example.ui.components.PinDotsRow
import com.example.ui.theme.LocalAjColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/**
 * Samsung Galaxy A34 One UI-styled lock screen supporting 5 mood gradients,
 * one-handed keypad shift, silent 5s mindful breathing pause, scrambled keypad,
 * biometric prompt, and cooldown banner.
 */
@Composable
fun LockGateContent(
    appName: String,
    appIcon: ImageBitmap?,
    subtitle: String,
    showFingerprint: Boolean,
    store: LockStore,
    onUnlocked: () -> Unit,
    onRequestFingerprint: () -> Unit,
    lockScreenStyle: LockScreenStyle = LockScreenStyle.ONE_UI,
    customMessage: String = "",
    scheduleNote: String? = null,
    logAppLabel: String = appName,
    scrambledKeypad: Boolean = false,
    scrambleSeed: Int = 0,
    keypadAlignment: KeypadAlignment = KeypadAlignment.CENTER,
    mindfulPauseEnabled: Boolean = false,
    keypadHapticsEnabled: Boolean = true,
    showDateAndBattery: Boolean = true,
    bigClockEnabled: Boolean = true,
    strongBiometricOnly: Boolean = false,
    isPreviewMode: Boolean = false,
    onMindfulPauseFinished: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    cancelLabel: String = "Cancel"
) {
    val context = LocalContext.current
    val ajColors = LocalAjColors.current

    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    var cooldownRemainingMs by remember {
        mutableLongStateOf(if (isPreviewMode) 0L else store.getRemainingCooldownMs())
    }
    var currentTimeText by remember { mutableStateOf(formatNowTime()) }
    var currentDateText by remember { mutableStateOf(formatNowDate()) }
    var batteryInfo by remember { mutableStateOf(readBatteryInfo(context)) }
    var pauseSecondsLeft by remember(mindfulPauseEnabled, scrambleSeed) {
        mutableIntStateOf(if (mindfulPauseEnabled) 5 else 0)
    }
    var notifiedPauseFinished by remember(mindfulPauseEnabled, scrambleSeed) {
        mutableStateOf(false)
    }

    LaunchedEffect(Unit) {
        while (true) {
            currentTimeText = formatNowTime()
            currentDateText = formatNowDate()
            batteryInfo = readBatteryInfo(context)
            delay(15_000L)
        }
    }

    LaunchedEffect(mindfulPauseEnabled, scrambleSeed, pauseSecondsLeft) {
        if (mindfulPauseEnabled && pauseSecondsLeft > 0) {
            delay(1_000L)
            if (pauseSecondsLeft > 0) {
                pauseSecondsLeft -= 1
            }
        } else if (mindfulPauseEnabled && pauseSecondsLeft <= 0 && !notifiedPauseFinished) {
            notifiedPauseFinished = true
            onMindfulPauseFinished?.invoke()
        }
    }

    val inCooldown = cooldownRemainingMs > 0L
    val cooldownSeconds = if (inCooldown) ceil(cooldownRemainingMs / 1000.0).toInt() else 0

    LaunchedEffect(inCooldown) {
        while (true) {
            val left = store.getRemainingCooldownMs()
            cooldownRemainingMs = left
            if (left <= 0L) break
            delay(250L)
        }
    }

    val backgroundBrush = when (lockScreenStyle) {
        LockScreenStyle.ONE_UI -> if (ajColors.isDark) {
            Brush.verticalGradient(listOf(Color(0xFF0A1224), Color(0xFF010101), Color(0xFF010101)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFE7F0FF), Color(0xFFF6F6F8), Color(0xFFF6F6F8)))
        }
        LockScreenStyle.AMOLED -> Brush.verticalGradient(
            listOf(Color(0xFF000000), Color(0xFF030305))
        )
        LockScreenStyle.COBALT -> Brush.verticalGradient(
            listOf(Color(0xFF0C2A78), Color(0xFF0D47C9), Color(0xFF06163F))
        )
        LockScreenStyle.EMERALD -> Brush.verticalGradient(
            listOf(Color(0xFF064E3B), Color(0xFF047857), Color(0xFF022C22))
        )
        LockScreenStyle.SUNSET -> Brush.verticalGradient(
            listOf(Color(0xFF7C2D12), Color(0xFFB45309), Color(0xFF3B0764))
        )
    }

    val isDarkMood = lockScreenStyle != LockScreenStyle.ONE_UI
    val primaryTextColor = if (isDarkMood) Color.White else MaterialTheme.colorScheme.onBackground
    val secondaryTextColor = when (lockScreenStyle) {
        LockScreenStyle.ONE_UI -> MaterialTheme.colorScheme.onSurfaceVariant
        LockScreenStyle.AMOLED -> Color(0xFF9EA6B5)
        LockScreenStyle.COBALT -> Color(0xFFD2E2FF)
        LockScreenStyle.EMERALD -> Color(0xFFD1FAE5)
        LockScreenStyle.SUNSET -> Color(0xFFFFEDD5)
    }
    val keyBgColor = when (lockScreenStyle) {
        LockScreenStyle.ONE_UI -> null
        LockScreenStyle.AMOLED -> Color(0xFF15161B)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val keyFgColor = if (isDarkMood) Color.White else null
    val keyBorderColor = when (lockScreenStyle) {
        LockScreenStyle.ONE_UI -> null
        LockScreenStyle.AMOLED -> Color(0xFF262830)
        else -> Color.White.copy(alpha = 0.22f)
    }
    val accentColor = when (lockScreenStyle) {
        LockScreenStyle.ONE_UI -> MaterialTheme.colorScheme.primary
        LockScreenStyle.AMOLED -> Color(0xFF3E91FF)
        LockScreenStyle.COBALT -> Color(0xFF4CC9F0)
        LockScreenStyle.EMERALD -> Color(0xFF34D399)
        LockScreenStyle.SUNSET -> Color(0xFFFBBF24)
    }
    val dotEmptyColor = when (lockScreenStyle) {
        LockScreenStyle.ONE_UI -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        LockScreenStyle.AMOLED -> Color(0xFF383B44)
        else -> Color.White.copy(alpha = 0.35f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Galaxy Lock Screen area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Locked",
                    tint = secondaryTextColor.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = currentTimeText,
                    fontSize = if (bigClockEnabled) 44.sp else 14.sp,
                    fontWeight = if (bigClockEnabled) FontWeight.Light else FontWeight.Medium,
                    letterSpacing = if (bigClockEnabled) (-1.5).sp else 0.sp,
                    lineHeight = if (bigClockEnabled) 46.sp else 18.sp,
                    color = if (bigClockEnabled) primaryTextColor else secondaryTextColor
                )
                if (showDateAndBattery) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = currentDateText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = secondaryTextColor.copy(alpha = 0.85f)
                        )
                        val bat = batteryInfo
                        if (bat != null) {
                            Text(
                                text = "·",
                                fontSize = 12.sp,
                                color = secondaryTextColor.copy(alpha = 0.65f)
                            )
                            Icon(
                                imageVector = if (bat.isCharging) {
                                    Icons.Rounded.BatteryChargingFull
                                } else {
                                    Icons.Rounded.BatteryStd
                                },
                                contentDescription = if (bat.isCharging) "Charging" else "Battery",
                                tint = secondaryTextColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${bat.percent}%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = secondaryTextColor.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
                if (isPreviewMode) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "Preview mode",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryTextColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (appIcon != null) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (!isDarkMood) ajColors.cardSurface else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = appIcon,
                                contentDescription = "$appName icon",
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(17.dp))
                            )
                        }
                    }
                } else {
                    OneUiAssetBadge(
                        iconRes = if (isDarkMood || ajColors.isDark) {
                            R.drawable.ic_onelock_brand_dark
                        } else {
                            R.drawable.ic_onelock_brand
                        },
                        contentDescription = "OneLock",
                        size = 76.dp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = appName,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 23.sp
                    ),
                    color = primaryTextColor,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (pauseSecondsLeft > 0) "Take a quiet breath before opening" else subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = secondaryTextColor,
                    textAlign = TextAlign.Center
                )

                if (!scheduleNote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (!isDarkMood) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                        } else {
                            Color.White.copy(alpha = 0.12f)
                        },
                        modifier = Modifier.testTag("lock_schedule_note")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = primaryTextColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = scheduleNote,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = primaryTextColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (customMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (!isDarkMood) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        }
                    ) {
                        Text(
                            text = customMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryTextColor,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (pauseSecondsLeft <= 0) {
                    Spacer(modifier = Modifier.height(22.dp))

                    PinDotsRow(
                        enteredLength = enteredPin.length,
                        shakeTrigger = shakeTrigger,
                        isError = errorMessage != null && !inCooldown,
                        filledColor = accentColor,
                        emptyColor = dotEmptyColor
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AnimatedVisibility(visible = inCooldown) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ajColors.coralSoft
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = ajColors.coral,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Try again in ${cooldownSeconds}s",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = ajColors.coral,
                                    modifier = Modifier.testTag("cooldown_banner")
                                )
                            }
                        }
                    }

                    if (!inCooldown) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (scrambledKeypad && errorMessage == null) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    tint = secondaryTextColor,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = errorMessage ?: if (scrambledKeypad) "Scrambled keypad" else " ",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = if (errorMessage != null) ajColors.coral else secondaryTextColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (showFingerprint && !inCooldown) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val bioPillBg = if (!isDarkMood) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)
                        } else {
                            Color.White.copy(alpha = 0.12f)
                        }
                        val bioPillBorder = if (!isDarkMood) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        } else {
                            Color.White.copy(alpha = 0.22f)
                        }
                        val bioPillContent = if (!isDarkMood) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.White
                        }
                        Surface(
                            onClick = onRequestFingerprint,
                            shape = RoundedCornerShape(50),
                            color = bioPillBg,
                            border = BorderStroke(1.dp, bioPillBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("lock_biometric_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (!strongBiometricOnly) {
                                    Icon(
                                        imageVector = Icons.Rounded.Face,
                                        contentDescription = null,
                                        tint = bioPillContent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    tint = bioPillContent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (strongBiometricOnly) "Fingerprint" else "Face & Fingerprint",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = bioPillContent
                                )
                            }
                        }
                    }
                }
            }

            // Bottom area: either Mindful 5s breathing ring OR One-handed Galaxy keypad
            if (pauseSecondsLeft > 0) {
                val progress by animateFloatAsState(
                    targetValue = pauseSecondsLeft / 5f,
                    animationSpec = tween(900),
                    label = "mindful_ring_progress"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 52.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(124.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(124.dp)) {
                            val stroke = 8.dp.toPx()
                            drawArc(
                                color = dotEmptyColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = accentColor,
                                startAngle = -90f,
                                sweepAngle = progress * 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${pauseSecondsLeft}s",
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    TextButton(
                        onClick = { pauseSecondsLeft = 0 },
                        modifier = Modifier.testTag("mindful_skip_button")
                    ) {
                        Text(
                            text = "Skip pause",
                            style = MaterialTheme.typography.labelLarge,
                            color = secondaryTextColor
                        )
                    }
                    if (onCancel != null) {
                        TextButton(onClick = onCancel) {
                            Text(
                                text = cancelLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = secondaryTextColor
                            )
                        }
                    }
                }
            } else {
                val horizontalAlign = when (keypadAlignment) {
                    KeypadAlignment.LEFT -> Alignment.Start
                    KeypadAlignment.CENTER -> Alignment.CenterHorizontally
                    KeypadAlignment.RIGHT -> Alignment.End
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (onCancel != null) 4.dp else 16.dp),
                    horizontalAlignment = horizontalAlign
                ) {
                    Box(
                        modifier = Modifier.widthIn(max = 310.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        OneUiPinKeypad(
                            enabled = !inCooldown,
                            showFingerprintButton = showFingerprint,
                            confirmEnabled = enteredPin.length >= PinSecurityManager.MIN_PIN_LENGTH,
                            scrambled = scrambledKeypad,
                            scrambleSeed = scrambleSeed,
                            keyContainerColor = keyBgColor,
                            keyContentColor = keyFgColor,
                            keyBorderColor = keyBorderColor,
                            accentColor = accentColor,
                            secondaryTextColor = secondaryTextColor,
                            onDigit = { digit ->
                                if (inCooldown) return@OneUiPinKeypad
                                if (enteredPin.length < PinSecurityManager.MAX_PIN_LENGTH) {
                                    if (keypadHapticsEnabled) {
                                        DeviceSettingsHelper.vibrateLight(context, errorPattern = false)
                                    }
                                    enteredPin += digit
                                    errorMessage = null
                                }
                            },
                            onBackspace = {
                                if (enteredPin.isNotEmpty()) {
                                    if (keypadHapticsEnabled) {
                                        DeviceSettingsHelper.vibrateLight(context, errorPattern = false)
                                    }
                                    enteredPin = enteredPin.dropLast(1)
                                    errorMessage = null
                                }
                            },
                            onConfirm = {
                                if (inCooldown || enteredPin.length < PinSecurityManager.MIN_PIN_LENGTH) {
                                    return@OneUiPinKeypad
                                }
                                if (isPreviewMode) {
                                    if (keypadHapticsEnabled) {
                                        DeviceSettingsHelper.vibrateLight(context, errorPattern = false)
                                    }
                                    enteredPin = ""
                                    errorMessage = null
                                    onUnlocked()
                                } else if (store.verifyPin(enteredPin)) {
                                    store.resetFailedAttempts()
                                    if (keypadHapticsEnabled) {
                                        DeviceSettingsHelper.vibrateLight(context, errorPattern = false)
                                    }
                                    enteredPin = ""
                                    errorMessage = null
                                    onUnlocked()
                                } else {
                                    if (keypadHapticsEnabled) {
                                        DeviceSettingsHelper.vibrateLight(context, errorPattern = true)
                                    }
                                    val cooldownMs = store.recordFailedPinAttempt(appLabel = logAppLabel)
                                    enteredPin = ""
                                    shakeTrigger += 1
                                    if (cooldownMs > 0L) {
                                        cooldownRemainingMs = store.getRemainingCooldownMs()
                                        errorMessage = null
                                    } else {
                                        val triesLeft = PinSecurityManager.remainingAttemptsBeforeCooldown(
                                            store.settings.value.failedAttempts
                                        )
                                        errorMessage = "Incorrect PIN · $triesLeft ${if (triesLeft == 1) "try" else "tries"} left"
                                    }
                                }
                            },
                            onFingerprint = {
                                if (!inCooldown) onRequestFingerprint()
                            }
                        )
                    }

                    if (onCancel != null) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            TextButton(
                                onClick = onCancel,
                                modifier = Modifier.testTag("lock_gate_cancel_button")
                            ) {
                                Text(
                                    text = cancelLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = secondaryTextColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class BatterySnapshot(val percent: Int, val isCharging: Boolean)

private fun formatNowTime(): String {
    return SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
}

private fun formatNowDate(): String {
    return SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date())
}

private fun readBatteryInfo(context: android.content.Context): BatterySnapshot? {
    return runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        BatterySnapshot(percent = (level * 100) / scale, isCharging = charging)
    }.getOrNull()
}
