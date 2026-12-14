package com.example.custom.ui.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.custom.core.accessibility.HubAccessibilityService
import com.example.custom.core.i18n.LocalAppStrings
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus
import com.example.custom.ui.theme.TransitCard as Card
import com.example.custom.ui.theme.TransitPalette
import com.example.custom.ui.theme.TransitButton as Button
import com.example.custom.ui.theme.TransitOutlinedButton as OutlinedButton
import com.example.custom.ui.theme.TransitTextButton as TextButton
import com.example.custom.ui.theme.TransitShape
import com.example.custom.ui.theme.transitBevelBorder

object OnboardingPrefs {
    private const val PREFS_NAME = "custom_hub_onboarding"
    private const val KEY_COMPLETED = "onboarding_completed"

    fun isCompleted(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_COMPLETED, false)

    fun setCompleted(context: Context, completed: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_COMPLETED, completed)
            .apply()
    }
}

@Composable
fun OnboardingWizardDialog(
    resumeTrigger: Int,
    onRequestRuntimePermissions: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onDismissSessionOnly: () -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val serviceRunning by HubAccessibilityService.isRunning.collectAsState()
    val shizukuStatus by ShizukuHelper.status.collectAsState()

    val locationOk = remember(resumeTrigger) { PermissionHelper.hasLocationPermission(context) }
    val notificationOk = remember(resumeTrigger) { PermissionHelper.hasNotificationPermission(context) }
    val bgLocOk = remember(resumeTrigger) {
        PermissionHelper.hasBackgroundLocationPermission(context)
    }
    val exactAlarmOk = remember(resumeTrigger) {
        PermissionHelper.canScheduleExactAlarms(context)
    }
    val accessibilityOk = serviceRunning || remember(resumeTrigger) {
        PermissionHelper.isAccessibilityServiceEnabled(context)
    }
    val overlayOk = remember(resumeTrigger) {
        PermissionHelper.canDrawOverlays(context)
    }
    val shizukuOk = shizukuStatus == ShizukuStatus.READY

    val step1Done = locationOk && notificationOk && bgLocOk && exactAlarmOk
    val step2Done = accessibilityOk && overlayOk
    val step3Done = shizukuOk
    val completedSteps = listOf(step1Done, step2Done, step3Done).count { it }

    AlertDialog(
        onDismissRequest = onDismissSessionOnly,
        modifier = Modifier.transitBevelBorder(),
        shape = TransitShape,
        containerColor = TransitPalette.surface,
        titleContentColor = TransitPalette.ink,
        textContentColor = TransitPalette.ink,
        tonalElevation = 0.dp,
        title = {
            Column {
                Text(
                    text = strings.onboardingTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.onboardingProgress(completedSteps, 3),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!step1Done) {
                    StepCard(
                        stepTitle = strings.onboardingStepPrefix(1, strings.onboardingStep1Title),
                        done = step1Done
                    ) {
                        Text(
                            text = strings.onboardingStep1Body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!locationOk || !notificationOk) {
                            val label = when {
                                locationOk -> strings.onboardingNotificationLabel
                                notificationOk -> strings.onboardingLocationLabel
                                else -> strings.onboardingLocNotifLabel
                            }
                            StatusItemRow(label, false) {
                                OutlinedButton(onClick = onRequestRuntimePermissions) {
                                    Text(strings.onboardingGrantBtn)
                                }
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !bgLocOk) {
                            StatusItemRow(strings.onboardingBgLocLabel, false) {
                                OutlinedButton(
                                    onClick = onRequestBackgroundLocation,
                                    enabled = PermissionHelper.hasLocationPermission(context)
                                ) { Text(strings.onboardingGrantBgBtn) }
                            }
                        }
                        if (!exactAlarmOk) {
                            StatusItemRow(strings.onboardingExactAlarmLabel, false) {
                                OutlinedButton(onClick = { PermissionHelper.openExactAlarmSettings(context) }) {
                                    Text(strings.onboardingOpenSettingBtn)
                                }
                            }
                        }
                    }
                }

                if (!step2Done) {
                    StepCard(
                        stepTitle = strings.onboardingStepPrefix(2, strings.onboardingStep2Title),
                        done = step2Done
                    ) {
                        Text(
                            text = strings.onboardingStep2Body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!accessibilityOk) {
                            StatusItemRow(strings.onboardingAccLabel, false) {
                                OutlinedButton(onClick = { PermissionHelper.openAccessibilitySettings(context) }) {
                                    Text(strings.onboardingOpenAccBtn)
                                }
                            }
                            Text(
                                text = strings.onboardingAccTip,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!overlayOk) {
                            StatusItemRow(strings.onboardingOverlayLabel, false) {
                                OutlinedButton(onClick = { PermissionHelper.openOverlaySettings(context) }) {
                                    Text(strings.onboardingGrantOverlayBtn)
                                }
                            }
                        }
                    }
                }

                if (!step3Done) {
                    StepCard(
                        stepTitle = strings.onboardingStepPrefix(3, strings.onboardingStep3Title),
                        done = step3Done
                    ) {
                        Text(
                            text = strings.onboardingStep3Body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = strings.onboardingShizukuHowTo,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!shizukuOk) {
                            StatusItemRow(
                                label = when (shizukuStatus) {
                                    ShizukuStatus.READY -> strings.onboardingShizukuReady
                                    ShizukuStatus.PERMISSION_REQUIRED -> strings.onboardingShizukuNeedsPerm
                                    ShizukuStatus.DISCONNECTED -> strings.onboardingShizukuDisconnected
                                },
                                ok = false
                            ) {
                                when (shizukuStatus) {
                                    ShizukuStatus.READY -> {}
                                    ShizukuStatus.PERMISSION_REQUIRED -> {
                                        Button(onClick = { ShizukuHelper.requestPermission() }) {
                                            Text(strings.onboardingApproveShizuku)
                                        }
                                    }
                                    ShizukuStatus.DISCONNECTED -> {
                                        OutlinedButton(onClick = { openShizukuAppOrSite(context) }) {
                                            Text(strings.onboardingOpenShizuku)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onComplete) {
                Text(if (completedSteps == 3) strings.onboardingDoneAll else strings.onboardingSaveAndEnter)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissSessionOnly) {
                Text(strings.onboardingRemindLater)
            }
        }
    )
}

@Composable
private fun StepCard(
    stepTitle: String,
    done: Boolean,
    content: @Composable () -> Unit
) {
    Card(
        containerColor = TransitPalette.elevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stepTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

@Composable
private fun StatusItemRow(
    label: String,
    ok: Boolean,
    action: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
        }
        if (!ok) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                action()
            }
        }
    }
}

private fun openShizukuAppOrSite(context: Context) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
    } else {
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://shizuku.rikka.app/download/")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(webIntent)
    }
}
