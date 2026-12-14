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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.core.i18n.LocalAppStrings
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
import com.example.custom.ui.theme.TransitCard as Card
import com.example.custom.ui.theme.TransitPalette
import com.example.custom.ui.theme.TransitSwitch as Switch
import com.example.custom.ui.theme.TransitShape
import com.example.custom.ui.theme.TransitButton as Button
import com.example.custom.ui.theme.TransitOutlinedButton as OutlinedButton
import com.example.custom.ui.theme.transitBevelBorder

object ShabbatModeFeature : FeaturePlugin {

    const val FEATURE_ID = "shabbat_mode"

    override val metadata = FeatureMetadata(
        id = FEATURE_ID,
        title = AppStrings.Hebrew.shabbatTitle,
        subtitle = AppStrings.Hebrew.shabbatSubtitle,
        category = FeatureCategory.AUTOMATION,
        icon = Icons.Rounded.NightsStay
    )

    override fun localizedTitle(strings: AppStrings): String = strings.shabbatTitle

    override fun localizedSubtitle(strings: AppStrings): String = strings.shabbatSubtitle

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
            ShizukuHelper.status,
            LanguageRepository.language
        ) { cfg, shizukuStatus, lang ->
            val strings = AppStrings.forLanguage(lang)
            val locale = LanguageRepository.effectiveLocale(lang)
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
                !cfg.enabled -> strings.shabbatStatusOff
                cfg.isShabbatModeActive -> strings.shabbatStatusActive
                window == null -> strings.shabbatStatusWaitingLoc
                else -> strings.shabbatStatusScheduled
            }

            val summary = if (window != null) {
                val place = cfg.locationLabel.ifBlank { strings.shabbatSavedLocationFallback }
                strings.shabbatSummaryTimes(
                    place,
                    formatDateTime(window.entryTimeMillis, locale),
                    formatDateTime(window.exitTimeMillis, locale)
                )
            } else {
                strings.shabbatSummaryNeedLoc
            }

            FeatureUiState(
                isEnabled = cfg.enabled,
                isActiveNow = cfg.isShabbatModeActive,
                statusBadge = badge,
                summaryText = summary,
                requirements = buildRequirements(context, shizukuStatus, strings)
            )
        }
    }

    private fun buildRequirements(
        context: Context,
        shizukuStatus: ShizukuStatus,
        strings: AppStrings
    ): List<RequirementCheck> {
        val hasLoc = PermissionHelper.hasLocationPermission(context)
        val exactAlarm = PermissionHelper.canScheduleExactAlarms(context)
        val hasSecure = PermissionHelper.hasWriteSecureSettings(context)
        val shizukuReady = shizukuStatus == ShizukuStatus.READY

        return listOf(
            RequirementCheck(
                id = "shabbat_location",
                title = strings.shabbatReqLocTitle,
                description = strings.shabbatReqLocDesc,
                isSatisfied = hasLoc,
                isRequired = true,
                actionLabel = strings.shabbatReqLocBtn,
                onFixClick = { PermissionHelper.openAppDetailsSettings(it) }
            ),
            RequirementCheck(
                id = "shabbat_exact_alarm",
                title = strings.shabbatReqExactTitle,
                description = strings.shabbatReqExactDesc,
                isSatisfied = exactAlarm,
                isRequired = true,
                actionLabel = strings.shabbatReqExactBtn,
                onFixClick = { PermissionHelper.openExactAlarmSettings(it) }
            ),
            RequirementCheck(
                id = "shabbat_shizuku",
                title = strings.shabbatReqShizukuTitle,
                description = if (shizukuReady) strings.shabbatReqShizukuReadyDesc else strings.shabbatReqShizukuMissingDesc,
                isSatisfied = shizukuReady || hasSecure,
                isRequired = false,
                actionLabel = if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                    strings.shabbatReqShizukuApproveBtn
                } else {
                    strings.shabbatReqShizukuDetailsBtn
                },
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
        val currentLang by LanguageRepository.language.collectAsState()
        val strings = LocalAppStrings.current
        val locale = LanguageRepository.effectiveLocale(currentLang)
        val scope = rememberCoroutineScope()

        val now by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
            while (true) {
                value = System.currentTimeMillis()
                kotlinx.coroutines.delay(15_000L)
            }
        }
        val hebrew = LanguageRepository.isHebrew(currentLang)
        val nextLabel: (ShabbatAction) -> String = { action ->
            when (action) {
                ShabbatAction.ENTRY -> if (hebrew) "הפעלת מצב שבת" else "Start Shabbat Mode"
                ShabbatAction.EXIT -> if (hebrew) "סיום מצב שבת" else "End Shabbat Mode"
                ShabbatAction.ALARM -> if (hebrew) "שעון מעורר" else "Wake-up alarm"
            }
        }
        val window = if (cfg.latitude != null && cfg.longitude != null) {
            SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
                nowMillis = now,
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
            Card(
                containerColor = TransitPalette.elevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (cfg.locationLabel.isNotBlank()) {
                            strings.shabbatCurrentLocation(cfg.locationLabel)
                        } else {
                            strings.shabbatNoLocationYet
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (cfg.latitude != null) {
                        val fixTime = validLocationFixTime(cfg.locationUpdatedAtMillis, now)
                        val fixText = if (fixTime == 0L) {
                            if (hebrew) "זמן מדידת המיקום לא ידוע" else "Location fix time unknown"
                        } else {
                            val age = (now - fixTime) / 60_000
                            val date = formatDateTime(fixTime, locale)
                            if (hebrew) "מיקום נמדד: $date (לפני $age דקות)" else "Location fix: $date ($age min ago)"
                        }
                        Text(fixText, style = MaterialTheme.typography.bodySmall)
                    }
                    if (cfg.enabled && window != null) {
                        nextShabbatAction(window, cfg.alarmEnabled, now)?.let { (action, time) ->
                            val label = nextLabel(action)
                            val whenText = formatDateTime(time, locale)
                            Text(if (hebrew) "הפעולה הבאה לפי התכנון: $label, $whenText"
                                else "Next planned action: $label, $whenText", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (window != null) {
                        Text(
                            text = strings.shabbatEntryTime(formatDateTime(window.entryTimeMillis, locale)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = strings.shabbatExitTime(formatDateTime(window.exitTimeMillis, locale)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (cfg.alarmEnabled) {
                            Text(
                                text = strings.shabbatAlarmPreview(
                                    formatTime(window.firstAlarmMillis, locale),
                                    cfg.alarmRingSeconds,
                                    formatTime(window.secondAlarmMillis, locale),
                                    cfg.alarmRingSeconds
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Text(
                            text = strings.shabbatNeedLocHint,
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
                        Text(strings.shabbatRefreshLocationBtn)
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.shabbatTzeitMethodTitle, style = MaterialTheme.typography.titleSmall)
                    TzeitAngle.entries.forEach { angle ->
                        FilterChip(
                            modifier = Modifier.transitBevelBorder(),
                            selected = cfg.tzeitAngle == angle,
                            onClick = {
                                ShabbatRepository.update(context) { it.copy(tzeitAngle = angle) }
                                ShabbatScheduler.scheduleAll(context)
                            },
                            label = { Text(strings.tzeitLabel(angle)) }
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(strings.shabbatTogglesTitle, style = MaterialTheme.typography.titleSmall)
                    ToggleRow(strings.shabbatToggleLocation, cfg.toggleLocation) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleLocation = v) }
                    }
                    ToggleRow(strings.shabbatToggleBatterySaver, cfg.toggleBatterySaver) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleBatterySaver = v) }
                    }
                    ToggleRow(strings.shabbatToggleWifi, cfg.toggleWifi) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleWifi = v) }
                    }
                    ToggleRow(strings.shabbatToggleBluetooth, cfg.toggleBluetooth) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleBluetooth = v) }
                    }
                    ToggleRow(strings.shabbatToggleAutoSync, cfg.toggleAutoSync) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleAutoSync = v) }
                    }
                    ToggleRow(strings.shabbatToggleDnd, cfg.toggleDoNotDisturb) { v ->
                        ShabbatRepository.update(context) { it.copy(toggleDoNotDisturb = v) }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleRow(strings.shabbatAlarmTitle, cfg.alarmEnabled) { v ->
                        ShabbatRepository.update(context) { it.copy(alarmEnabled = v) }
                        ShabbatScheduler.scheduleAll(context)
                    }
                    Text(
                        text = strings.shabbatAlarmDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { ShabbatAlarmService.startAlarm(context, round = 1, ringSeconds = 10) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.shabbatTestAlarmBtn)
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.shabbatSystemControlTitle, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = when (shizukuStatus) {
                            ShizukuStatus.READY -> strings.shabbatShizukuReadyText
                            ShizukuStatus.PERMISSION_REQUIRED -> strings.shabbatShizukuPermText
                            ShizukuStatus.DISCONNECTED -> strings.shabbatShizukuMissingText
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                        Button(
                            onClick = { ShizukuHelper.requestPermission() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(strings.shabbatApproveShizukuBtn)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                scope.launch { ShabbatDeviceController.enterShabbatMode(context) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.shabbatEnterNowBtn)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch { ShabbatDeviceController.exitShabbatMode(context) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.shabbatExitNowBtn)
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

    private fun formatDateTime(millis: Long, locale: Locale): String {
        val fmt = SimpleDateFormat("EEEE HH:mm", locale)
        return fmt.format(Date(millis))
    }

    private fun formatTime(millis: Long, locale: Locale): String {
        val fmt = SimpleDateFormat("HH:mm", locale)
        return fmt.format(Date(millis))
    }
}
