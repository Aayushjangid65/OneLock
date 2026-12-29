package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.PinSecurityManager
import com.example.ui.theme.LocalAjColors
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Classic Samsung One UI centered "Viewing Area" header with generous top breathing room.
 */
@Composable
fun OneUiLargeHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    badge: (@Composable () -> Unit)? = null,
    centered: Boolean = true
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 42.dp, bottom = 22.dp),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    ) {
        if (badge != null) {
            badge()
            Spacer(modifier = Modifier.height(10.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start
        )
    }
}

/**
 * Samsung Device Care-inspired protection ring hero card for the top of the Apps tab.
 */
@Composable
fun OneUiProtectionRingCard(
    scorePercent: Int,
    statusTitle: String,
    statusSubtitle: String,
    ringColor: Color,
    actionLabel: String?,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ajColors = LocalAjColors.current
    val animatedSweep by animateFloatAsState(
        targetValue = (scorePercent.coerceIn(0, 100) / 100f) * 360f,
        animationSpec = tween(650),
        label = "protection_ring_sweep"
    )
    val trackColor = if (ajColors.isDark) Color(0xFF28282F) else Color(0xFFEAEAEF)

    OneUiGroupedCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(86.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(86.dp)) {
                    val strokeWidth = 9.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$scorePercent",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 26.sp
                    )
                    Text(
                        text = "score",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(18.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (actionLabel != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onActionClick,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = ringColor),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("device_care_action_button")
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OneUiStatusPill(
    label: String,
    dotColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    textColor: Color = dotColor
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun OneUiSectionLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 26.dp, end = 24.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
fun OneUiGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val ajColors = LocalAjColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = RoundedCornerShape(28.dp),
        color = ajColors.cardSurface,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun OneUiDivider(startIndentDp: Int = 72) {
    val ajColors = LocalAjColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndentDp.dp, end = 20.dp)
            .height(0.8.dp)
            .background(ajColors.divider)
    )
}

/**
 * Authentic Samsung One UI Settings colorful squircle icon badge.
 */
@Composable
fun OneUiIconBadge(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    val subtleGradient = Brush.verticalGradient(
        listOf(
            containerColor.copy(alpha = 0.92f),
            containerColor
        )
    )
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(subtleGradient),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(21.dp)
        )
    }
}

/**
 * Renders one of the custom OneLock Samsung One UI squircle icon assets.
 */
@Composable
fun OneUiAssetBadge(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 40.dp
) {
    Image(
        painter = painterResource(id = iconRes),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
}

/**
 * Signature Samsung One UI sleek capsule toggle switch.
 */
@Composable
fun OneUiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val ajColors = LocalAjColors.current
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            checked -> MaterialTheme.colorScheme.primary
            ajColors.isDark -> Color(0xFF47474E)
            else -> Color(0xFFC5C6CC)
        },
        animationSpec = tween(160),
        label = "samsung_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "samsung_switch_thumb"
    )

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(46.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (enabled) 1f else 0.7f))
            )
        }
    }
}

/**
 * Animated PIN indicator supporting variable-length 4–12 digit PINs.
 */
@Composable
fun PinDotsRow(
    enteredLength: Int,
    shakeTrigger: Int,
    isError: Boolean,
    modifier: Modifier = Modifier,
    filledColor: Color = MaterialTheme.colorScheme.primary,
    emptyColor: Color = MaterialTheme.colorScheme.outline
) {
    val ajColors = LocalAjColors.current
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            for (delta in listOf(18f, -18f, 12f, -12f, 6f, -6f, 0f)) {
                shakeOffset.animateTo(delta, tween(durationMillis = 42))
            }
        }
    }

    val minSlots = PinSecurityManager.MIN_PIN_LENGTH
    val totalSlots = maxOf(minSlots, enteredLength)

    val dotSpacing = if (totalSlots > 8) 9.dp else 14.dp

    Row(
        modifier = modifier
            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
            .height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(dotSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until totalSlots) {
            val filled = i < enteredLength
            val dotColor by animateColorAsState(
                targetValue = when {
                    isError -> ajColors.coral
                    filled -> filledColor
                    else -> emptyColor
                },
                animationSpec = tween(140),
                label = "pin_dot_color"
            )
            val size by animateDpAsState(
                targetValue = if (filled) 14.dp else 11.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "pin_dot_size"
            )
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

private val KEYPAD_LETTERS = mapOf(
    "2" to "ABC",
    "3" to "DEF",
    "4" to "GHI",
    "5" to "JKL",
    "6" to "MNO",
    "7" to "PQRS",
    "8" to "TUV",
    "9" to "WXYZ"
)

/**
 * Authentic Samsung Galaxy numeric keypad with ABC sub-letters, optional scrambling,
 * crisp circular touch keys, Fingerprint & Confirm buttons.
 */
@Composable
fun OneUiPinKeypad(
    enabled: Boolean,
    showFingerprintButton: Boolean,
    confirmEnabled: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    onFingerprint: () -> Unit = {},
    scrambled: Boolean = false,
    scrambleSeed: Int = 0,
    keyContainerColor: Color? = null,
    keyContentColor: Color? = null,
    keyBorderColor: Color? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryTextColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val digits = remember(scrambled, scrambleSeed) {
        val base = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        if (scrambled) {
            base.shuffled(Random(System.nanoTime() xor scrambleSeed.toLong()))
        } else {
            base
        }
    }
    val rows = listOf(
        digits.subList(0, 3),
        digits.subList(3, 6),
        digits.subList(6, 9)
    )
    val lastDigit = digits[9]

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEach { digit ->
                    KeypadDigitButton(
                        digit = digit,
                        letters = if (scrambled) null else KEYPAD_LETTERS[digit],
                        enabled = enabled,
                        containerOverride = keyContainerColor,
                        contentOverride = keyContentColor,
                        borderOverride = keyBorderColor,
                        secondaryColor = secondaryTextColor,
                        onClick = { onDigit(digit) }
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showFingerprintButton) {
                KeypadIconButton(
                    icon = Icons.Rounded.Fingerprint,
                    contentDesc = "Unlock with fingerprint",
                    enabled = enabled,
                    tint = keyContentColor ?: accentColor,
                    containerColor = accentColor.copy(alpha = if (keyContentColor != null) 0.28f else 0.14f),
                    testTag = "keypad_fingerprint_button",
                    onClick = onFingerprint
                )
            } else {
                KeypadIconButton(
                    icon = Icons.AutoMirrored.Rounded.Backspace,
                    contentDesc = "Delete digit",
                    enabled = enabled,
                    tint = secondaryTextColor,
                    containerColor = Color.Transparent,
                    testTag = "keypad_backspace_button",
                    onClick = onBackspace
                )
            }

            KeypadDigitButton(
                digit = lastDigit,
                letters = if (scrambled) null else KEYPAD_LETTERS[lastDigit],
                enabled = enabled,
                containerOverride = keyContainerColor,
                contentOverride = keyContentColor,
                borderOverride = keyBorderColor,
                secondaryColor = secondaryTextColor,
                onClick = { onDigit(lastDigit) }
            )

            KeypadIconButton(
                icon = Icons.Rounded.Check,
                contentDesc = "Confirm PIN",
                enabled = enabled && confirmEnabled,
                tint = if (enabled && confirmEnabled) Color.White else secondaryTextColor,
                containerColor = if (enabled && confirmEnabled) {
                    accentColor
                } else {
                    (keyContainerColor ?: MaterialTheme.colorScheme.surfaceVariant).copy(alpha = 0.7f)
                },
                testTag = "keypad_confirm_button",
                onClick = onConfirm
            )
        }

        if (showFingerprintButton) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Transparent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = enabled, onClick = onBackspace)
                    .testTag("keypad_backspace_secondary")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Delete digit",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Delete",
                        style = MaterialTheme.typography.labelLarge,
                        color = secondaryTextColor
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: String,
    letters: String?,
    enabled: Boolean,
    containerOverride: Color?,
    contentOverride: Color?,
    borderOverride: Color?,
    secondaryColor: Color,
    onClick: () -> Unit
) {
    val ajColors = LocalAjColors.current
    val interaction = remember { MutableInteractionSource() }
    val bgColor = containerOverride ?: if (ajColors.isDark) Color(0xFF1F1F24) else Color(0xFFECECEF)
    val fgColor = contentOverride ?: MaterialTheme.colorScheme.onSurface
    val border = borderOverride?.let { BorderStroke(1.dp, it) }

    Surface(
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = digit }
            .testTag("keypad_digit_$digit"),
        shape = CircleShape,
        color = bgColor.copy(alpha = if (enabled) bgColor.alpha else bgColor.alpha * 0.45f),
        border = border
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = digit,
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 32.sp,
                color = fgColor.copy(alpha = if (enabled) 1f else 0.35f)
            )
            if (!letters.isNullOrEmpty()) {
                Text(
                    text = letters,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondaryColor.copy(alpha = if (enabled) 0.85f else 0.3f),
                    lineHeight = 11.sp
                )
            }
        }
    }
}

@Composable
private fun KeypadIconButton(
    icon: ImageVector,
    contentDesc: String,
    enabled: Boolean,
    tint: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag),
        shape = CircleShape,
        color = containerColor.copy(alpha = if (enabled) 1f else 0.45f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = tint.copy(alpha = if (enabled) 1f else 0.4f),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
