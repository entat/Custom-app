package com.example.custom.features.shabbat

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.custom.core.plugin.FeatureCategory
import com.example.custom.core.plugin.FeatureMetadata
import com.example.custom.core.plugin.FeaturePlugin
import com.example.custom.core.plugin.FeatureUiState
import com.example.custom.core.plugin.RequirementCheck
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ShabbatModeFeature : FeaturePlugin {

    const val FEATURE_ID = "shabbat_mode"

    override val metadata = FeatureMetadata(
        id = FEATURE_ID,
        title = "מצב שבת אוטומטי",
        subtitle = "מופעל בשקיעה ונכבה בצאת הכוכבים לפי מיקומך: חוסך סוללה (מיקום, Wi-Fi, בלוטות׳, חיסכון) + שעון מעורר 09:00",
        category = FeatureCategory.AUTOMATION,
        icon = Icons.Rounded.NightsStay
    )

    override fun isEnabled(context: Context): Boolean =
        ShabbatRepository.load(context).enabled

    override fun setEnabled(context: Context, enabled: Boolean) {
        ShabbatRepository.update(context) { it.copy(enabled = enabled) }
        ShabbatScheduler.scheduleAll(context)
    }

    override fun onAppStart(context: Context) {
        ShabbatRepository.load(context)
        ShabbatScheduler.scheduleAll(context)
    }

    override fun onSystemReschedule(context: Context) {
        ShabbatScheduler.scheduleAll(context)
    }

    override fun observeUiState(context: Context): Flow<FeatureUiState> {
        ShabbatRepository.load(context)
        return combine(
            ShabbatRepository.state,
            ShizukuHelper.status
        ) { cfg, shizukuStatus ->
            val window = if (cfg.latitude != null && cfg.longitude != null) {
                SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
                    nowMillis = System.currentTimeMillis(),
                    latitude = cfg.latitude,
                    longitude = cfg.longitude,
                    tzeitAngle = cfg.tzeitAngle,
                    sunsetOffsetMinutes = cfg.sunsetOffsetMinutes,
                    alarmHour = cfg.alarmHour,
                    alarmMinute = cfg.alarmMinute,
                    alarmRingSeconds = cfg.alarmRingSeconds,
                    alarmGapMinutes = cfg.alarmGapMinutes
                )
            } else {
                null
            }

            val badge = when {
                !cfg.enabled -> "כבוי"
                cfg.isShabbatModeActive -> "פעיל כעת (שבת)"
                window == null -> "ממתין למיקום"
                else -> "מתוזמן לשבת"
            }

            val summary = if (window != null) {
                val place = cfg.locationLabel.ifBlank { "מיקום שמור" }
                "מיקום: $place • שקיעה: ${formatDateTime(window.entryTimeMillis)} • צאת הכוכבים: ${formatDateTime(window.exitTimeMillis)}"
            } else {
                "אשר גישה למיקום ורענן כדי לחשב שקיעה וצאת הכוכבים באזורך"
            }

            FeatureUiState(
                isEnabled = cfg.enabled,
                isActiveNow = cfg.isShabbatModeActive,
                statusBadge = badge,
                summaryText = summary,
                requirements = buildRequirements(context, shizukuStatus)
            )
        }
    }

    private fun buildRequirements(
        context: Context,
        shizukuStatus: ShizukuStatus
    ): List<RequirementCheck> {
        val hasLoc = PermissionHelper.hasLocationPermission(context)
        val exactAlarm = PermissionHelper.canScheduleExactAlarms(context)
        val hasSecure = PermissionHelper.hasWriteSecureSettings(context)
        val shizukuReady = shizukuStatus == ShizukuStatus.READY

        return listOf(
            RequirementCheck(
                id = "shabbat_location",
                title = "הרשאת מיקום",
                description = "דרושה כדי לחשב את השקיעה וצאת הכוכבים במיקומך הנוכחי.",
                isSatisfied = hasLoc,
                isRequired = true,
                actionLabel = "פתח הגדרות",
                onFixClick = { PermissionHelper.openAppDetailsSettings(it) }
            ),
            RequirementCheck(
                id = "shabbat_exact_alarm",
                title = "הרשאת תזמון מדויק (Exact Alarm)",
                description = "מאפשרת הפעלה מדויקת בשקיעה, כיבוי בצאת הכוכבים ושעון מעורר ב-09:00.",
                isSatisfied = exactAlarm,
                isRequired = true,
                actionLabel = "אשר תזמון",
                onFixClick = { PermissionHelper.openExactAlarmSettings(it) }
            ),
            RequirementCheck(
                id = "shabbat_shizuku",
                title = "Shizuku / WRITE_SECURE_SETTINGS (לכיבוי Wi-Fi, בלוטות׳, מיקום וחיסכון)",
                description = if (shizukuReady) {
                    "Shizuku מחובר — שליטה מלאה בכל מתגי המערכת."
                } else {
                    "באנדרואיד 13+ אפליקציה רגילה חסומה מלכבות Wi-Fi/Bluetooth/מיקום/חיסכון סוללה בלי Shizuku (או הרשאת ADB)."
                },
                isSatisfied = shizukuReady || hasSecure,
                isRequired = false,
                actionLabel = if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) "אשר Shizuku" else "פרטי אפליקציה",
                onFixClick = {
                    if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                        ShizukuHelper.requestPermission()
                    } else {
                        PermissionHelper.openAppDetailsSettings(it)
                    }
                }
            )
        )
    }

    @Composable
    override fun SettingsContent(context: Context) {
        val cfg by ShabbatRepository.state.collectAsState()
        val shizukuStatus by ShizukuHelper.status.collectAsState()
        val scope = rememberCoroutineScope()

        val window = if (cfg.latitude != null && cfg.longitude != null) {
            SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
                nowMillis = System.currentTimeMillis(),
                latitude = cfg.latitude!!,
                longitude = cfg.longitude!!,
                tzeitAngle = cfg.tzeitAngle,
                sunsetOffsetMinutes = cfg.sunsetOffsetMinutes,
                alarmHour = cfg.alarmHour,
                alarmMinute = cfg.alarmMinute,
                alarmRingSeconds = cfg.alarmRingSeconds,
                alarmGapMinutes = cfg.alarmGapMinutes
            )
        } else {
            null
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Location & Computed Zmanim Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (cfg.locationLabel.isNotBlank()) "מיקום נוכחי: ${cfg.locationLabel}" else "מיקום טרם נקבע",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (window != null) {
                        Text(
                            text = "כניסת מצב שבת (שקיעה): ${formatDateTime(window.entryTimeMillis)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "יציאת מצב שבת (צאת הכוכבים): ${formatDateTime(window.exitTimeMillis)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (cfg.alarmEnabled) {
                            Text(
                                text = "שעון שבת: ${formatTime(window.firstAlarmMillis)} (${cfg.alarmRingSeconds} שנ׳) ואז ${formatTime(window.secondAlarmMillis)} (${cfg.alarmRingSeconds} שנ׳)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Text(
                            text = "לחץ על רענון מיקום כדי לחשב זמני שקיעה וצאת הכוכבים.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (cfg.lastActionSummary.isNotBlank()) {
                        Text(
                            text = cfg.lastActionSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                ShabbatLocationProvider.refreshAndSaveLocation(context)
                                ShabbatScheduler.scheduleAll(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("רענן מיקום וחשב זמנים מחדש")
                    }
                }
            }

            // Tzeit calculation angle selector
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("שיטת חישוב צאת הכוכבים", style = MaterialTheme.typography.titleSmall)
                    TzeitAngle.entries.forEach { angle ->
                        FilterChip(
                            selected = cfg.tzeitAngle == angle,
                            onClick = {
                                ShabbatRepository.update(context) { it.copy(tzeitAngle = angle) }
                                ShabbatScheduler.scheduleAll(context)
                            },
                            label = { Text(angle.label) }
                        )
                    }
                }
            }

            // Power-saving toggles
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("מה לכבות / להפעיל בכניסת שבת (ולשחזר במוצ״ש)", style = MaterialTheme.typography.titleSmall)
                    ToggleRow("כיבוי מיקום (GPS)", cfg.toggleLocation) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleLocation = v) }
                    }
                    ToggleRow("הפעלת חיסכון בסוללה", cfg.toggleBatterySaver) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleBatterySaver = v) }
                    }
                    ToggleRow("כיבוי Wi-Fi", cfg.toggleWifi) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleWifi = v) }
                    }
                    ToggleRow("כיבוי Bluetooth", cfg.toggleBluetooth) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleBluetooth = v) }
                    }
                    ToggleRow("כיבוי סנכרון אוטומטי ברקע", cfg.toggleAutoSync) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleAutoSync = v) }
                    }
                    ToggleRow("מצב נא לא להפריע (DND)", cfg.toggleDoNotDisturb) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleDoNotDisturb = v) }
                    }
                }
            }

            // Shabbat 09:00 Alarm Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleRow(
                        "שעון מעורר לשבת ב-09:00 (דקה + הפסקה 5 דק׳ + דקה)",
                        cfg.alarmEnabled
                    ) { v ->
                        ShabbatRepository.update(context) { it.copy(alarmEnabled = v) }
                        ShabbatScheduler.scheduleAll(context)
                    }
                    Text(
                        text = "השעון נדלק אוטומטית ב-09:00 לדקה אחת, מפסיק לבד (ללא צורך בנגיעה), ממתין 5 דקות ופועל שוב לדקה אחת ב-09:06.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { ShabbatAlarmService.startAlarm(context, round = 1, ringSeconds = 10) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("בדוק שעון מעורר (10 שניות)")
                    }
                }
            }

            // Shizuku / Manual test controls
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("בדיקה ושליטת מערכת", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = when (shizukuStatus) {
                            ShizukuStatus.READY -> "Shizuku מחובר ומוכן — שליטה מלאה ב-Wi-Fi, Bluetooth, מיקום וחיסכון סוללה."
                            ShizukuStatus.PERMISSION_REQUIRED -> "Shizuku פועל אך ממתין לאישור הרשאה."
                            ShizukuStatus.NOT_RUNNING -> "Shizuku לא פועל. כדי לכבות אוטומטית Wi-Fi, Bluetooth, מיקום וחיסכון בסוללה באנדרואיד 13+, מומלץ להפעיל Shizuku (אלחוטית דרך Wireless Debugging)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                        Button(
                            onClick = { ShizukuHelper.requestPermission() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("אשר הרשאת Shizuku")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                scope.launch {
                                    ShabbatDeviceController.enterShabbatMode(context)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("הפעל מצב שבת")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    ShabbatDeviceController.exitShabbatMode(context)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("כבה ושחזר")
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(end = 12.dp)
            )
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }

    private fun formatDateTime(millis: Long): String {
        val fmt = SimpleDateFormat("EEEE HH:mm", Locale("he"))
        return fmt.format(Date(millis))
    }

    private fun formatTime(millis: Long): String {
        val fmt = SimpleDateFormat("HH:mm", Locale("he"))
        return fmt.format(Date(millis))
    }
}
