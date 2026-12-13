package com.example.custom.ui.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.custom.core.accessibility.HubAccessibilityService
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus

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
    val serviceRunning by HubAccessibilityService.isRunning.collectAsState()
    val shizukuStatus by ShizukuHelper.status.collectAsState()

    // Re-read permission checks whenever resumeTrigger increments
    val locAndNotifOk = rememberCheck(resumeTrigger) {
        PermissionHelper.hasLocationPermission(context) &&
            PermissionHelper.hasNotificationPermission(context)
    }
    val bgLocOk = rememberCheck(resumeTrigger) {
        PermissionHelper.hasBackgroundLocationPermission(context)
    }
    val exactAlarmOk = rememberCheck(resumeTrigger) {
        PermissionHelper.canScheduleExactAlarms(context)
    }
    val accessibilityOk = serviceRunning || rememberCheck(resumeTrigger) {
        PermissionHelper.isAccessibilityServiceEnabled(context)
    }
    val overlayOk = rememberCheck(resumeTrigger) {
        PermissionHelper.canDrawOverlays(context)
    }
    val shizukuOk = shizukuStatus == ShizukuStatus.READY

    val step1Done = locAndNotifOk && bgLocOk && exactAlarmOk
    val step2Done = accessibilityOk && overlayOk
    val step3Done = shizukuOk
    val completedSteps = listOf(step1Done, step2Done, step3Done).count { it }

    AlertDialog(
        onDismissRequest = onDismissSessionOnly,
        title = {
            Column {
                Text(
                    text = "הגדרת Custom Hub — צעד אחר צעד",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "הושלמו $completedSteps מתוך 3 שלבים כדי שכל האוטומציות יעבדו אוטומטית",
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
                // Step 1: Location, Background Location, Notifications, Exact Alarm
                StepCard(
                    stepNumber = 1,
                    title = "מיקום (כולל ברקע), התראות ותזמון מדויק",
                    done = step1Done
                ) {
                    Text(
                        text = "דרוש לחישוב שקיעה וצאת הכוכבים לפי מיקומך, להפעלת מצב שבת ומצב לילה בדיוק בזמן, ולשעון המעורר ב-09:00.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusItemRow("מיקום והתראות", locAndNotifOk) {
                        OutlinedButton(onClick = onRequestRuntimePermissions) { Text("אשר") }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        StatusItemRow("מיקום ברקע ('אפשר תמיד')", bgLocOk) {
                            OutlinedButton(
                                onClick = onRequestBackgroundLocation,
                                enabled = PermissionHelper.hasLocationPermission(context)
                            ) { Text("אשר ברקע") }
                        }
                    }
                    StatusItemRow("תזמון מדויק (Exact Alarm)", exactAlarmOk) {
                        OutlinedButton(onClick = { PermissionHelper.openExactAlarmSettings(context) }) {
                            Text("פתח הגדרה")
                        }
                    }
                }

                // Step 2: Accessibility + Display Over Other Apps
                StepCard(
                    stepNumber = 2,
                    title = "שירות נגישות + תצוגה מעל אפליקציות",
                    done = step2Done
                ) {
                    Text(
                        text = "דרוש לזיהוי וחסימת פייסבוק (באפליקציה, בכל דפדפן, ב-Messenger וב-WebView) ולחסימת אפליקציות במצב שינה (00:30–07:00).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusItemRow("שירות נגישות Custom Hub", accessibilityOk) {
                        OutlinedButton(onClick = { PermissionHelper.openAccessibilitySettings(context) }) {
                            Text("פתח נגישות")
                        }
                    }
                    if (!accessibilityOk) {
                        Text(
                            text = "טיפ: במסך שייפתח בחר 'אפליקציות מותקנות' ← 'Custom Hub' ← הדלק.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    StatusItemRow("תצוגה מעל אפליקציות", overlayOk) {
                        OutlinedButton(onClick = { PermissionHelper.openOverlaySettings(context) }) {
                            Text("אשר תצוגה")
                        }
                    }
                }

                // Step 3: Shizuku
                StepCard(
                    stepNumber = 3,
                    title = "חיבור Shizuku (למצב שבת וכיבוי בלילה)",
                    done = step3Done
                ) {
                    Text(
                        text = "מאפשר לכבות אוטומטית Wi-Fi, בלוטות׳, מיקום וחיסכון סוללה בשבת (ולשחזר במוצ״ש), וכן לסגור אפליקציות פתוחות ב-00:30.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "הדרכה: פתח את אפליקציית Shizuku בטלפון ← הפעל דרך 'ניפוי באגים אלחוטי' (Wireless Debugging) ← חזור לכאן ולחץ 'אשר Shizuku'.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusItemRow(
                        label = when (shizukuStatus) {
                            ShizukuStatus.READY -> "Shizuku מחובר ומאושר"
                            ShizukuStatus.PERMISSION_REQUIRED -> "Shizuku פועל — ממתין לאישור"
                            ShizukuStatus.NOT_RUNNING -> "Shizuku עדיין לא פועל"
                        },
                        ok = shizukuOk
                    ) {
                        when (shizukuStatus) {
                            ShizukuStatus.READY -> {}
                            ShizukuStatus.PERMISSION_REQUIRED -> {
                                Button(onClick = { ShizukuHelper.requestPermission() }) {
                                    Text("אשר Shizuku")
                                }
                            }
                            ShizukuStatus.NOT_RUNNING -> {
                                OutlinedButton(onClick = { openShizukuAppOrSite(context) }) {
                                    Text("פתח Shizuku")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onComplete) {
                Text(if (completedSteps == 3) "סיימתי, כנס לאפליקציה" else "שמור והיכנס")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissSessionOnly) {
                Text("הזכר לי בפעם הבאה")
            }
        }
    )
}

@Composable
private fun rememberCheck(key: Int, check: () -> Boolean): Boolean =
    androidx.compose.runtime.remember(key) { check() }

@Composable
private fun StepCard(
    stepNumber: Int,
    title: String,
    done: Boolean,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (done) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
        ),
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
                    text = "שלב $stepNumber: $title",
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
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
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (!ok) {
            action()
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
