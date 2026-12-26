package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.DeviceSettingsHelper
import com.example.core.PinSecurityManager
import com.example.ui.components.OneUiAssetBadge
import com.example.ui.components.OneUiPinKeypad
import com.example.ui.components.OneUiStatusPill
import com.example.ui.components.PinDotsRow
import com.example.ui.theme.LocalAjColors

/**
 * Samsung Galaxy One UI-styled PIN setup screen (first launch and Change PIN).
 */
@Composable
fun PinSetupScreen(
    isChangingExistingPin: Boolean = false,
    onPinConfirmed: (String) -> Unit,
    onCancel: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val ajColors = LocalAjColors.current

    var firstPin by remember { mutableStateOf("") }
    var enteredPin by remember { mutableStateOf("") }
    var isConfirmStep by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }

    val backgroundBrush = if (ajColors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF0A1426), Color(0xFF010101), Color(0xFF010101)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFE7F0FF), Color(0xFFF6F6F8), Color(0xFFF6F6F8)))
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
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OneUiAssetBadge(
                    iconRes = if (ajColors.isDark) R.drawable.ic_onelock_brand_dark else R.drawable.ic_onelock_brand,
                    contentDescription = "OneLock",
                    size = 76.dp
                )

                Spacer(modifier = Modifier.height(14.dp))

                OneUiStatusPill(
                    label = if (isConfirmStep) "Step 2 of 2" else "Galaxy One UI · Offline",
                    dotColor = if (isConfirmStep) ajColors.emerald else MaterialTheme.colorScheme.primary,
                    containerColor = if (isConfirmStep) ajColors.emeraldSoft else MaterialTheme.colorScheme.primaryContainer
                )

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = when {
                        isConfirmStep -> "Confirm your PIN"
                        isChangingExistingPin -> "Set new PIN"
                        else -> "Set up OneLock"
                    },
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        isConfirmStep -> "Re-enter your ${firstPin.length}-digit PIN and tap the checkmark."
                        else -> "Enter 4 to 12 digits. Stored securely on this phone — never as plain text."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(modifier = Modifier.height(26.dp))

                PinDotsRow(
                    enteredLength = enteredPin.length,
                    shakeTrigger = shakeTrigger,
                    isError = errorMessage != null
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = errorMessage ?: if (enteredPin.isEmpty()) {
                        "Tap ✓ when finished"
                    } else {
                        "${enteredPin.length} ${if (enteredPin.length == 1) "digit" else "digits"}"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (errorMessage != null) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (errorMessage != null) ajColors.coral else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("pin_setup_status")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (onCancel != null || isConfirmStep) 4.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OneUiPinKeypad(
                    enabled = true,
                    showFingerprintButton = false,
                    confirmEnabled = enteredPin.length >= PinSecurityManager.MIN_PIN_LENGTH,
                    onDigit = { digit ->
                        if (enteredPin.length < PinSecurityManager.MAX_PIN_LENGTH) {
                            DeviceSettingsHelper.vibrateLight(context)
                            enteredPin += digit
                            errorMessage = null
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            DeviceSettingsHelper.vibrateLight(context)
                            enteredPin = enteredPin.dropLast(1)
                            errorMessage = null
                        }
                    },
                    onConfirm = {
                        if (enteredPin.length < PinSecurityManager.MIN_PIN_LENGTH) {
                            errorMessage = "Enter at least 4 digits."
                            shakeTrigger += 1
                            return@OneUiPinKeypad
                        }
                        if (!isConfirmStep) {
                            firstPin = enteredPin
                            enteredPin = ""
                            isConfirmStep = true
                            errorMessage = null
                        } else {
                            if (enteredPin == firstPin) {
                                DeviceSettingsHelper.vibrateLight(context)
                                val finalPin = enteredPin
                                firstPin = ""
                                enteredPin = ""
                                onPinConfirmed(finalPin)
                            } else {
                                DeviceSettingsHelper.vibrateLight(context, errorPattern = true)
                                enteredPin = ""
                                shakeTrigger += 1
                                errorMessage = "PINs didn't match. Try again."
                            }
                        }
                    }
                )

                when {
                    isConfirmStep -> {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = {
                                isConfirmStep = false
                                firstPin = ""
                                enteredPin = ""
                                errorMessage = null
                            },
                            modifier = Modifier.testTag("pin_setup_start_over_button")
                        ) {
                            Text(
                                text = "Start over",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    onCancel != null -> {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("pin_setup_cancel_button")
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
