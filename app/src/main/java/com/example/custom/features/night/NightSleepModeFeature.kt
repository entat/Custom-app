package com.example.custom.features.night

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate
import com.example.custom.core.accessibility.HubAccessibilityService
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.custom.ui.theme.TransitCard as Card
import com.example.custom.ui.theme.TransitSwitch as Switch
import com.example.custom.ui.theme.TransitPalette
import com.example.custom.ui.theme.TransitShape
import com.example.custom.ui.theme.TransitButton as Button
import com.example.custom.ui.theme.TransitOutlinedButton as OutlinedButton
import com.example.custom.ui.theme.transitBevelBorder

object NightSleepModeFeature : FeaturePlugin {

    const val FEATURE_ID = "night_sleep_mode"

    override val metadata = FeatureMetadata(
        id = FEATURE_ID,
        title = AppStrings.Hebrew.nightTitle,
        subtitle = AppStrings.Hebrew.nightSubtitle,
        category = FeatureCategory.WELLBEING,
        icon = Icons.Rounded.Bedtime
    )

    override fun localizedTitle(strings: AppStrings): String = strings.nightTitle

    override fun localizedSubtitle(strings: AppStrings): String = strings.nightSubtitle

    override fun isEnabled(context: Context): Boolean =
        NightModeRepository.load(context).enabled

    override fun setEnabled(context: Context, enabled: Boolean) {
        if (!enabled) NightModeRepository.release(context)
        NightModeRepository.update(context) {
            it.copy(enabled = enabled, releasedUntilMillis = if (enabled) 0L else it.releasedUntilMillis)
        }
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
            HubAccessibilityService.isRunning,
            LanguageRepository.language
        ) { cfg, serviceRunning, lang ->
            val strings = AppStrings.forLanguage(lang)
            val windowText = "${NightModeConfig.formatMinutes(cfg.startMinutesOfDay)}–${NightModeConfig.formatMinutes(cfg.endMinutesOfDay)}"
            val inWindowNow = cfg.shouldEnforce()
            val badge = when {
                !cfg.enabled -> strings.nightStatusOff
                !PermissionHelper.isAccessibilityServiceEnabled(context) -> strings.nightStatusNeedsAcc
                cfg.isTesting(android.os.SystemClock.elapsedRealtime()) -> strings.nightTestStatus
                inWindowNow -> strings.nightStatusActiveNow(windowText)
                cfg.isCurrentlyNightWindow() && cfg.releasedUntilMillis > System.currentTimeMillis() -> strings.nightReleasedStatus
                else -> strings.nightStatusScheduled(windowText)
            }
            val summary = if (inWindowNow) {
                strings.nightSummaryActive(cfg.lastBlockedLabel)
            } else {
                strings.nightSummaryScheduled(windowText)
            }

            FeatureUiState(
                isEnabled = cfg.enabled,
                isActiveNow = inWindowNow,
                statusBadge = badge,
                summaryText = summary,
                requirements = buildRequirements(context, serviceRunning, strings)
            )
        }
    }

    private fun buildRequirements(
        context: Context,
        serviceRunning: Boolean,
        strings: AppStrings
    ): List<RequirementCheck> {
        val accessibilityOk = serviceRunning || PermissionHelper.isAccessibilityServiceEnabled(context)
        val exactAlarmOk = PermissionHelper.canScheduleExactAlarms(context)
        val shizukuReady = ShizukuHelper.refreshStatus() == ShizukuStatus.READY

        return listOf(
            RequirementCheck(
                id = "night_accessibility",
                title = strings.nightReqAccTitle,
                description = strings.nightReqAccDesc,
                isSatisfied = accessibilityOk,
                isRequired = true,
                actionLabel = strings.nightReqAccBtn,
                onFixClick = { PermissionHelper.openAccessibilitySettings(it) }
            ),
            RequirementCheck(
                id = "night_exact_alarm",
                title = strings.nightReqExactTitle,
                description = strings.nightReqExactDesc,
                isSatisfied = exactAlarmOk,
                isRequired = true,
                actionLabel = strings.nightReqExactBtn,
                onFixClick = { PermissionHelper.openExactAlarmSettings(it) }
            ),
            RequirementCheck(
                id = "night_shizuku",
                title = strings.nightReqShizukuTitle,
                description = if (shizukuReady) strings.nightReqShizukuReady else strings.nightReqShizukuNotReady,
                isSatisfied = shizukuReady,
                isRequired = false,
                actionLabel = strings.nightReqShizukuBtn,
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
        val strings = LocalAppStrings.current
        val scope = rememberCoroutineScope()
        val serviceRunning by HubAccessibilityService.isRunning.collectAsState()
        LaunchedEffect(cfg.testUntilElapsedMillis) {
            if (cfg.testUntilElapsedMillis != 0L) {
                delay((cfg.testUntilElapsedMillis - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                NightModeRepository.load(context)
            }
        }

        var installedApps by remember { mutableStateOf<List<ClassifiedApp>>(emptyList()) }
        var isScanning by remember { mutableStateOf(true) }
        var searchQuery by remember { mutableStateOf("") }
        var filterMode by remember { mutableIntStateOf(0) }
        var scheduleExpanded by remember { mutableStateOf(true) }
        var extraOptionsExpanded by remember { mutableStateOf(false) }
        var appListExpanded by remember { mutableStateOf(false) }

        LaunchedEffect(cfg.customAllowedPackages, cfg.customBlockedPackages, strings) {
            isScanning = true
            installedApps = withContext(Dispatchers.IO) {
                NightAppClassifier.scanInstalledApps(context, cfg, strings)
            }
            isScanning = false
        }

        val blockedCount = installedApps.count { !it.effectiveAllowed }
        val allowedCount = installedApps.count { it.effectiveAllowed }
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

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NightSettingsSection(
                title = strings.nightScheduleSectionTitle,
                summary = strings.nightWindowTitle(
                    NightModeConfig.formatMinutes(cfg.startMinutesOfDay),
                    NightModeConfig.formatMinutes(cfg.endMinutesOfDay)
                ),
                expanded = scheduleExpanded,
                onToggle = { scheduleExpanded = !scheduleExpanded }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.nightWindowDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NightTimeAdjustmentRow(
                        label = strings.nightStartTimeLabel,
                        time = NightModeConfig.formatMinutes(cfg.startMinutesOfDay),
                        minusLabel = strings.nightStartMinus15,
                        plusLabel = strings.nightStartPlus15,
                        onMinus = {
                            val next = (cfg.startMinutesOfDay + 1440 - 15) % 1440
                            NightModeRepository.update(context) { it.copy(startMinutesOfDay = next) }
                            NightModeScheduler.scheduleNext(context)
                        },
                        onPlus = {
                            val next = (cfg.startMinutesOfDay + 15) % 1440
                            NightModeRepository.update(context) { it.copy(startMinutesOfDay = next) }
                            NightModeScheduler.scheduleNext(context)
                        }
                    )
                    HorizontalDivider()
                    NightTimeAdjustmentRow(
                        label = strings.nightEndTimeLabel,
                        time = NightModeConfig.formatMinutes(cfg.endMinutesOfDay),
                        minusLabel = strings.nightEndMinus15,
                        plusLabel = strings.nightEndPlus15,
                        onMinus = {
                            val next = (cfg.endMinutesOfDay + 1440 - 15) % 1440
                            NightModeRepository.update(context) { it.copy(endMinutesOfDay = next) }
                            NightModeScheduler.scheduleNext(context)
                        },
                        onPlus = {
                            val next = (cfg.endMinutesOfDay + 15) % 1440
                            NightModeRepository.update(context) { it.copy(endMinutesOfDay = next) }
                            NightModeScheduler.scheduleNext(context)
                        }
                    )
                    if (cfg.startMinutesOfDay != NightModeConfig.DEFAULT_START_MINUTE ||
                        cfg.endMinutesOfDay != NightModeConfig.DEFAULT_END_MINUTE) {
                        OutlinedButton(
                            onClick = {
                                NightModeRepository.update(context) {
                                    it.copy(
                                        startMinutesOfDay = NightModeConfig.DEFAULT_START_MINUTE,
                                        endMinutesOfDay = NightModeConfig.DEFAULT_END_MINUTE
                                    )
                                }
                                NightModeScheduler.scheduleNext(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(strings.nightResetDefaultWindow) }
                    }
                }
            }

            NightSettingsSection(
                title = strings.nightExtraTitle,
                summary = strings.nightExtraSummary,
                expanded = extraOptionsExpanded,
                onToggle = { extraOptionsExpanded = !extraOptionsExpanded }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleRow(strings.nightForceStopToggle, cfg.forceStopWithShizuku) { v ->
                        NightModeRepository.update(context) { it.copy(forceStopWithShizuku = v) }
                    }
                    ToggleRow(strings.nightGrayscaleToggle, cfg.enableGrayscaleAtNight) { v ->
                        NightModeRepository.update(context) { it.copy(enableGrayscaleAtNight = v) }
                    }
                    ToggleRow(strings.nightDndToggle, cfg.enableDndAtNight) { v ->
                        NightModeRepository.update(context) { it.copy(enableDndAtNight = v) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { NightModeRepository.startTest(context) },
                            enabled = cfg.enabled && serviceRunning,
                            modifier = Modifier.weight(1f)
                        ) { Text(strings.nightTestEnterBtn) }
                        OutlinedButton(
                            onClick = {
                                NightModeRepository.release(context)
                                scope.launch { NightModeController.exitNightMode(context) }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(strings.nightTestExitBtn) }
                    }
                }
            }

            NightSettingsSection(
                title = strings.nightClassifierTitle,
                summary = if (isScanning) {
                    strings.nightScanningApps
                } else {
                    strings.nightAppsSummary(blockedCount, allowedCount)
                },
                expanded = appListExpanded,
                onToggle = { appListExpanded = !appListExpanded }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.nightClassifierCounts(blockedCount, allowedCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(strings.nightSearchHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            modifier = Modifier.transitBevelBorder(),
                            selected = filterMode == 0,
                            onClick = { filterMode = 0 },
                            label = { Text(strings.nightFilterAll(installedApps.size)) }
                        )
                        FilterChip(
                            modifier = Modifier.transitBevelBorder(),
                            selected = filterMode == 1,
                            onClick = { filterMode = 1 },
                            label = { Text(strings.nightFilterBlocked(blockedCount)) }
                        )
                        FilterChip(
                            modifier = Modifier.transitBevelBorder(),
                            selected = filterMode == 2,
                            onClick = { filterMode = 2 },
                            label = { Text(strings.nightFilterAllowed(allowedCount)) }
                        )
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
                                    text = "${app.reason} • ${if (app.effectiveAllowed) strings.nightAppAllowedTag else strings.nightAppBlockedTag}",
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
    private fun NightSettingsSection(
        title: String,
        summary: String,
        expanded: Boolean,
        onToggle: () -> Unit,
        content: @Composable () -> Unit
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null
                    )
                }
                if (expanded) {
                    HorizontalDivider()
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    }

    @Composable
    private fun NightTimeAdjustmentRow(
        label: String,
        time: String,
        minusLabel: String,
        plusLabel: String,
        onMinus: () -> Unit,
        onPlus: () -> Unit
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(time, style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(onClick = onMinus) {
                Text(minusLabel)
            }
            OutlinedButton(onClick = onPlus) {
                Text(plusLabel)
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
