package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppSettings
import com.example.core.BiometricStatus
import com.example.core.LockRuleEvaluator
import com.example.ui.components.OneUiAssetBadge
import com.example.ui.components.OneUiDivider
import com.example.ui.components.OneUiGroupedCard
import com.example.ui.components.OneUiIconBadge
import com.example.ui.components.OneUiLargeHeader
import com.example.ui.components.OneUiSectionLabel
import com.example.ui.theme.LocalAjColors
import com.example.ui.theme.SamsungCatAmber
import com.example.ui.theme.SamsungCatBlue
import com.example.ui.theme.SamsungCatEmerald
import com.example.ui.theme.SamsungCatIndigo
import com.example.ui.theme.SamsungCatTeal

@Composable
fun GuideScreen(
    settings: AppSettings,
    accessibilityEnabled: Boolean,
    batteryUnrestricted: Boolean,
    biometricStatus: BiometricStatus,
    onOpenAccessibility: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ajColors = LocalAjColors.current
    var healthCheckSummary by remember { mutableStateOf<String?>(null) }

    val activeSchedulesCount = remember(settings.schedules) {
        val (dayIso, minute) = LockRuleEvaluator.currentDayAndMinute()
        settings.schedules.count { it.enabled && it.isActiveAt(dayIso, minute) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        item(key = "header") {
            OneUiLargeHeader(
                title = "Guide",
                subtitle = "Galaxy A34 setup tips & honest limits",
                badge = {
                    OneUiAssetBadge(
                        iconRes = R.drawable.ic_onelock_setup_guide,
                        contentDescription = "Setup guide",
                        size = 54.dp
                    )
                },
                centered = true
            )
        }

        item(key = "health_label") { OneUiSectionLabel("Security health check") }
        item(key = "health_card") {
            val checksPassed = listOf(
                settings.isPinSet,
                accessibilityEnabled,
                batteryUnrestricted,
                biometricStatus == BiometricStatus.AVAILABLE
            ).count { it }
            OneUiGroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OneUiIconBadge(
                            icon = Icons.Rounded.VerifiedUser,
                            containerColor = when {
                                checksPassed == 4 -> SamsungCatEmerald
                                accessibilityEnabled -> SamsungCatAmber
                                else -> ajColors.coral
                            },
                            iconTint = Color.White
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$checksPassed of 4 core checks ready",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${settings.lockedPackages.size} locked apps · ${settings.perAppRelockTimings.size} custom rules · $activeSchedulesCount active schedules",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HealthPill(
                            label = if (settings.isPinSet) "PIN: Set" else "PIN: Missing",
                            ok = settings.isPinSet,
                            modifier = Modifier.weight(1f)
                        )
                        HealthPill(
                            label = if (settings.flagSecureEnabled) "Screenshots: Blocked" else "Screenshots: Allowed",
                            ok = settings.flagSecureEnabled,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val issues = buildList {
                                if (!settings.isPinSet) add("set a PIN")
                                if (!accessibilityEnabled) add("turn on Accessibility")
                                if (!batteryUnrestricted) add("set Battery to Unrestricted")
                                if (settings.lockedPackages.isEmpty() && settings.schedules.isEmpty()) {
                                    add("lock at least 1 app or add a schedule")
                                }
                            }
                            healthCheckSummary = if (issues.isEmpty()) {
                                "Healthy — OneLock is ready to protect ${settings.lockedPackages.size} apps offline ($activeSchedulesCount schedules active right now)."
                            } else {
                                "Needs attention: ${issues.joinToString(", ")}."
                            }
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("guide_run_health_check")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Run quick health check")
                    }

                    healthCheckSummary?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (msg.startsWith("Healthy")) ajColors.emerald else SamsungCatAmber,
                            modifier = Modifier.testTag("guide_health_check_result")
                        )
                    }
                }
            }
        }

        item(key = "checklist_label") { OneUiSectionLabel("Setup checklist") }
        item(key = "checklist_card") {
            OneUiGroupedCard {
                ChecklistRow(
                    done = accessibilityEnabled,
                    title = "Accessibility Service",
                    subtitle = if (accessibilityEnabled) "Active — watching for locked apps" else "Tap to enable OneLock Protection",
                    onClick = onOpenAccessibility,
                    testTag = "guide_check_accessibility"
                )
                OneUiDivider(startIndentDp = 56)
                ChecklistRow(
                    done = batteryUnrestricted,
                    title = "Battery set to Unrestricted",
                    subtitle = if (batteryUnrestricted) "Ready — won't sleep in background" else "Tap → Battery → Unrestricted",
                    onClick = onOpenBattery,
                    testTag = "guide_check_battery"
                )
                OneUiDivider(startIndentDp = 56)
                ChecklistRow(
                    done = biometricStatus == BiometricStatus.AVAILABLE,
                    title = "Fingerprint or Face enrolled",
                    subtitle = when (biometricStatus) {
                        BiometricStatus.AVAILABLE -> "Ready — Fingerprint (strong) & Face both supported"
                        BiometricStatus.NONE_ENROLLED -> "Add Fingerprint or Face in phone Settings"
                        BiometricStatus.UNAVAILABLE -> "PIN works normally without biometric sensor"
                    },
                    onClick = onOpenSecuritySettings,
                    testTag = "guide_check_fingerprint"
                )
            }
        }

        item(key = "install_label") { OneUiSectionLabel("Galaxy A34 install steps") }
        item(key = "install_card") {
            OneUiGroupedCard {
                StepRow("1", "Install the APK", "Copy the APK to your Galaxy A34 and tap it in My Files. Allow unknown apps if asked, then tap Install.", SamsungCatBlue)
                OneUiDivider()
                StepRow("2", "Allow restricted settings", "If Accessibility looks grayed out, open OneLock's App info, tap ⋮ (top right), and choose \"Allow restricted settings\".", SamsungCatIndigo)
                OneUiDivider()
                StepRow("3", "Enable Accessibility", "Go to Settings → Accessibility → Installed apps → OneLock Protection and toggle On.", SamsungCatTeal)
                OneUiDivider()
                StepRow("4", "Set Battery Unrestricted", "Open OneLock's App info → Battery → Unrestricted so One UI won't put it to sleep.", SamsungCatEmerald)
            }
        }

        item(key = "tile_label") { OneUiSectionLabel("Quick Settings tile") }
        item(key = "tile_card") {
            OneUiGroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OneUiAssetBadge(
                        iconRes = R.drawable.ic_onelock_app_locking,
                        contentDescription = null,
                        size = 40.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "Swipe down twice from the top of your screen, tap the pencil (Edit) icon, and drag \"Lock now\" into your Quick Settings panel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "limits_label") { OneUiSectionLabel("What OneLock can't block") }
        item(key = "limits_card") {
            OneUiGroupedCard {
                LimitationHeader(
                    title = "Honest Android limits",
                    subtitle = "Standard non-root apps can't override the system."
                )
                OneUiDivider()
                LimitationItem("Usage Access & Overlay not required: OneLock detects locked apps through Accessibility Service only, keeping permissions minimal and offline.")
                LimitationItem("Internal app navigation (e.g. Instagram feed → chat): Unlocks persist per app package, not per screen. Re-lock timing defaults to 1 min after leaving.")
                LimitationItem("Samsung Face vs Fingerprint: Galaxy A34 Face recognition is Class 2 (convenient, not 3D Face ID). Toggle \"Strict fingerprint only\" in Settings for maximum security.")
                LimitationItem("Uninstall or Force Stop: Anyone can remove OneLock inside Settings → Apps (lock Settings with Uninstall guard to deter this).")
                LimitationItem("Safe Mode & Factory Reset: Safe Mode pauses third-party Accessibility services until you restart normally.")
                LimitationItem("Samsung screen lock matters most: Always keep a strong main lock screen PIN and fingerprint enabled.")
                LimitationItem("Previews & quick flashes: Notification or Recents previews may appear before opening, and ultra-fast switches can flash briefly.")
                LimitationItem("Physical access with ADB: Someone watching you type your PIN or using computer developer tools can bypass any app locker.")
            }
        }

        item(key = "privacy_label") { OneUiSectionLabel("Privacy promise") }
        item(key = "privacy_card") {
            val ajColors = LocalAjColors.current
            OneUiGroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OneUiAssetBadge(
                        iconRes = if (ajColors.isDark) R.drawable.ic_onelock_brand_dark else R.drawable.ic_onelock_brand,
                        contentDescription = null,
                        size = 40.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "100% Offline",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "No internet permission, no ads, no tracking, and no analytics. Your PIN is salted, hashed, and stored strictly on this phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    done: Boolean,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val ajColors = LocalAjColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (done) "Complete" else "Needs setup",
            tint = if (done) ajColors.emerald else SamsungCatAmber
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HealthPill(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    val ajColors = LocalAjColors.current
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = if (ok) ajColors.emeraldSoft else ajColors.cardSubtle,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (ok) ajColors.emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun StepRow(
    number: String,
    title: String,
    body: String,
    badgeColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        OneUiAssetBadge(
            iconRes = when (number) {
                "1" -> R.drawable.ic_onelock_setup_guide
                "2" -> R.drawable.ic_onelock_anti_snoop
                "3" -> R.drawable.ic_onelock_app_locking
                else -> R.drawable.ic_onelock_smart_triggers
            },
            contentDescription = null,
            size = 40.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Step $number · $title",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LimitationHeader(title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OneUiAssetBadge(
            iconRes = R.drawable.ic_onelock_wrong_pin,
            contentDescription = null,
            size = 40.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LimitationItem(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
