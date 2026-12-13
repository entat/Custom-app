package com.example.custom.features.night

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate
import com.example.custom.core.accessibility.HubAccessibilityService
import com.example.custom.core.plugin.FeatureCategory
import com.example.custom.core.plugin.FeatureMetadata
import com.example.custom.core.plugin.FeaturePlugin
import com.example.custom.core.plugin.FeatureUiState
import com.example.custom.core.plugin.RequirementCheck
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object NightSleepModeFeature : FeaturePlugin {

    const val FEATURE_ID = "night_sleep_mode"

    override val metadata = FeatureMetadata(
        id = FEATURE_ID,
        title = "מצב שינה וכיבוי לילה",
        subtitle = "מ-00:30 עד 07:00 חוסם ומכבה כל אפליקציה שעלולה להשאיר ער (כולל פייסבוק בכל מצב) ומשאיר רק אפליקציות נחוצות",
        category = FeatureCategory.WELLBEING,
        icon = Icons.Rounded.Bedtime
    )

    override fun isEnabled(context: Context): Boolean =
        NightModeRepository.load(context).enabled

    override fun setEnabled(context: Context, enabled: Boolean) {
        NightModeRepository.update(context) { it.copy(enabled = enabled) }
        NightModeScheduler.scheduleNext(context)
    }

    override fun onAppStart(context: Context) {
        NightModeRepository.load(context)
        NightModeScheduler.scheduleNext(context)
    }

    override fun onSystemReschedule(context: Context) {
        NightModeScheduler.scheduleNext(context)
    }

    override fun createAccessibilityDelegate(context: Context): AccessibilityFeatureDelegate {
        return NightAccessibilityDelegate(context.applicationContext)
    }

    override fun observeUiState(context: Context): Flow<FeatureUiState> {
        NightModeRepository.load(context)
        return combine(
            NightModeRepository.state,
            HubAccessibilityService.isRunning
        ) { cfg, serviceRunning ->
            val windowText = "${NightModeConfig.formatMinutes(cfg.startMinutesOfDay)}–${NightModeConfig.formatMinutes(cfg.endMinutesOfDay)}"
            val inWindowNow = cfg.enabled && cfg.isCurrentlyNightWindow()
            val badge = when {
                !cfg.enabled -> "כבוי"
                !PermissionHelper.isAccessibilityServiceEnabled(context) -> "דורש שירות נגישות"
                inWindowNow -> "פעיל כעת ($windowText)"
                else -> "מתוזמן ($windowText)"
            }
            val summary = if (inWindowNow) {
                "חסימת לילה פעילה עכשיו — מותרות רק אפליקציות נחוצות" +
                    if (cfg.lastBlockedLabel.isNotBlank()) " • נחסם לאחרונה: ${cfg.lastBlockedLabel}" else ""
            } else {
                "פועל אוטומטית בין $windowText • מסווג חכם אפליקציות מותקנות"
            }

            FeatureUiState(
                isEnabled = cfg.enabled,
                isActiveNow = inWindowNow,
                statusBadge = badge,
                summaryText = summary,
                requirements = buildRequirements(context, serviceRunning)
            )
        }
    }

    private fun buildRequirements(context: Context, serviceRunning: Boolean): List<RequirementCheck> {
        val accessibilityOk = serviceRunning || PermissionHelper.isAccessibilityServiceEnabled(context)
        val exactAlarmOk = PermissionHelper.canScheduleExactAlarms(context)
        val overlayOk = PermissionHelper.canDrawOverlays(context)
        val shizukuReady = ShizukuHelper.refreshStatus() == ShizukuStatus.READY

        return listOf(
            RequirementCheck(
                id = "night_accessibility",
                title = "שירות נגישות (Accessibility)",
                description = "חוסם מיד כל אפליקציה לא-חיונית (כולל פייסבוק, יוטיוב, אינסטגרם ודפדפנים) בין 00:30 ל-07:00.",
                isSatisfied = accessibilityOk,
                isRequired = true,
                actionLabel = "פתח נגישות",
                onFixClick = { PermissionHelper.openAccessibilitySettings(it) }
            ),
            RequirementCheck(
                id = "night_exact_alarm",
                title = "הרשאת תזמון מדויק (Exact Alarm)",
                description = "מפעילה אוטומטית את כיבוי הלילה ב-00:30 ומשחררת ב-07:00.",
                isSatisfied = exactAlarmOk,
                isRequired = true,
                actionLabel = "אשר תזמון",
                onFixClick = { PermissionHelper.openExactAlarmSettings(it) }
            ),
            RequirementCheck(
                id = "night_overlay",
                title = "תצוגה מעל אפליקציות",
                description = "מאפשרת להציג מסך מצב לילה מעל כל אפליקציה שנפתחת בלילה.",
                isSatisfied = overlayOk,
                isRequired = false,
                actionLabel = "אשר תצוגה מעל",
                onFixClick = { PermissionHelper.openOverlaySettings(it) }
            ),
            RequirementCheck(
                id = "night_shizuku",
                title = "Shizuku (לסגירה כפויה ב-00:30 ומצב שחור-לבן)",
                description = if (shizukuReady) {
                    "Shizuku מחובר — יסגור אפליקציות פתוחות ב-00:30."
                } else {
                    "אופציונלי: מאפשר סגירה כפויה (force-stop) ב-00:30 והפעלת מסך שחור-לבן."
                },
                isSatisfied = shizukuReady,
                isRequired = false,
                actionLabel = "חבר Shizuku",
                onFixClick = {
                    if (ShizukuHelper.refreshStatus() == ShizukuStatus.PERMISSION_REQUIRED) {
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
        val cfg by NightModeRepository.state.collectAsState()
        val scope = rememberCoroutineScope()

        var installedApps by remember { mutableStateOf<List<ClassifiedApp>>(emptyList()) }
        var isScanning by remember { mutableStateOf(true) }
        var searchQuery by remember { mutableStateOf("") }
        var filterMode by remember { mutableStateOf(0) } // 0 = all, 1 = blocked, 2 = allowed

        LaunchedEffect(cfg.customAllowedPackages, cfg.customBlockedPackages) {
            isScanning = true
            installedApps = withContext(Dispatchers.IO) {
                NightAppClassifier.scanInstalledApps(context, cfg)
            }
            isScanning = false
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Schedule card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "שעות כיבוי לילה: ${NightModeConfig.formatMinutes(cfg.startMinutesOfDay)} עד ${NightModeConfig.formatMinutes(cfg.endMinutesOfDay)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "בשעות אלו כל אפליקציה לא-חיונית תיחסם (גם פייסבוק, ללא קשר לזמן שנשאר ממכסת ה-10 דקות).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val next = (cfg.startMinutesOfDay + 1440 - 15) % 1440
                                NightModeRepository.update(context) { it.copy(startMinutesOfDay = next) }
                                NightModeScheduler.scheduleNext(context)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("התחלה -15 דק׳") }
                        OutlinedButton(
                            onClick = {
                                val next = (cfg.startMinutesOfDay + 15) % 1440
                                NightModeRepository.update(context) { it.copy(startMinutesOfDay = next) }
                                NightModeScheduler.scheduleNext(context)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("התחלה +15 דק׳") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val next = (cfg.endMinutesOfDay + 1440 - 15) % 1440
                                NightModeRepository.update(context) { it.copy(endMinutesOfDay = next) }
                                NightModeScheduler.scheduleNext(context)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("סיום -15 דק׳") }
                        OutlinedButton(
                            onClick = {
                                val next = (cfg.endMinutesOfDay + 15) % 1440
                                NightModeRepository.update(context) { it.copy(endMinutesOfDay = next) }
                                NightModeScheduler.scheduleNext(context)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("סיום +15 דק׳") }
                    }
                    if (cfg.startMinutesOfDay != 30 || cfg.endMinutesOfDay != 420) {
                        OutlinedButton(
                            onClick = {
                                NightModeRepository.update(context) {
                                    it.copy(startMinutesOfDay = 30, endMinutesOfDay = 420)
                                }
                                NightModeScheduler.scheduleNext(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("אפס לברירת מחדל (00:30 – 07:00)") }
                    }
                }
            }

            // Extra behavior toggles
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("הגדרות לילה נוספות", style = MaterialTheme.typography.titleSmall)
                    ToggleRow("סגור בכוח אפליקציות פתוחות ב-00:30 (דורש Shizuku)", cfg.forceStopWithShizuku) { v ->
                        NightModeRepository.update(context) { it.copy(forceStopWithShizuku = v) }
                    }
                    ToggleRow("מצב מסך שחור-לבן בלילה (דורש Shizuku)", cfg.enableGrayscaleAtNight) { v ->
                        NightModeRepository.update(context) { it.copy(enableGrayscaleAtNight = v) }
                    }
                    ToggleRow("הפעל 'נא לא להפריע' בלילה", cfg.enableDndAtNight) { v ->
                        NightModeRepository.update(context) { it.copy(enableDndAtNight = v) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { scope.launch { NightModeController.enterNightMode(context) } },
                            modifier = Modifier.weight(1f)
                        ) { Text("בדיקת סגירת לילה") }
                        OutlinedButton(
                            onClick = { scope.launch { NightModeController.exitNightMode(context) } },
                            modifier = Modifier.weight(1f)
                        ) { Text("שחרר מצב לילה") }
                    }
                }
            }

            // Smart Classified Apps List
            val blockedCount = installedApps.count { !it.effectiveAllowed }
            val allowedCount = installedApps.count { it.effectiveAllowed }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "סיווג חכם של האפליקציות במכשיר",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (isScanning) {
                            "סורק ומסווג את האפליקציות המותקנות..."
                        } else {
                            "נחסמות בלילה: $blockedCount • מותרות (נחוצות): $allowedCount\nסמן מתג 'מותר' עבור כל אפליקציה שתרצה להשאיר פתוחה בלילה."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("חיפוש אפליקציה...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = filterMode == 0,
                            onClick = { filterMode = 0 },
                            label = { Text("הכל (${installedApps.size})") }
                        )
                        FilterChip(
                            selected = filterMode == 1,
                            onClick = { filterMode = 1 },
                            label = { Text("נחסמות ($blockedCount)") }
                        )
                        FilterChip(
                            selected = filterMode == 2,
                            onClick = { filterMode = 2 },
                            label = { Text("נחוצות ($allowedCount)") }
                        )
                    }

                    val filtered = remember(installedApps, searchQuery, filterMode) {
                        installedApps.filter { app ->
                            val matchesSearch = searchQuery.isBlank() ||
                                app.label.contains(searchQuery, ignoreCase = true) ||
                                app.packageName.contains(searchQuery, ignoreCase = true)
                            val matchesFilter = when (filterMode) {
                                1 -> !app.effectiveAllowed
                                2 -> app.effectiveAllowed
                                else -> true
                            }
                            matchesSearch && matchesFilter
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    filtered.take(80).forEachIndexed { idx, app ->
                        if (idx > 0) HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${app.reason} • ${if (app.effectiveAllowed) "מותר בלילה" else "נחסם בלילה"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (app.effectiveAllowed) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            Switch(
                                checked = app.effectiveAllowed,
                                enabled = !app.isSystemSafeLocked,
                                onCheckedChange = { allowed ->
                                    NightModeRepository.setAppNightAllowed(context, app.packageName, allowed)
                                }
                            )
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
}
