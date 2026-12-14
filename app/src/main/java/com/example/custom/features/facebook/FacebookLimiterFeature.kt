package com.example.custom.features.facebook

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.roundToInt
import com.example.custom.ui.theme.TransitCard as Card
import com.example.custom.ui.theme.TransitPalette
import com.example.custom.ui.theme.TransitSwitch as Switch

object FacebookLimiterFeature : FeaturePlugin {

    const val FEATURE_ID = "facebook_limiter"

    override val allowsInAppToggle: Boolean = false

    override val metadata = FeatureMetadata(
        id = FEATURE_ID,
        title = AppStrings.Hebrew.fbTitle,
        subtitle = AppStrings.Hebrew.fbSubtitle,
        category = FeatureCategory.WELLBEING,
        icon = Icons.Rounded.Shield
    )

    override fun localizedTitle(strings: AppStrings): String = strings.fbTitle

    override fun localizedSubtitle(strings: AppStrings): String = strings.fbSubtitle

    override fun isEnabled(context: Context): Boolean =
        FacebookUsageRepository.load(context).enabled

    override fun setEnabled(context: Context, enabled: Boolean) = Unit

    override fun onAppStart(context: Context) {
        FacebookUsageRepository.load(context)
    }

    override fun createAccessibilityDelegate(context: Context): AccessibilityFeatureDelegate {
        return FacebookAccessibilityDelegate(context.applicationContext)
    }

    override fun observeUiState(context: Context): Flow<FeatureUiState> {
        FacebookUsageRepository.load(context)
        return combine(
            FacebookUsageRepository.state,
            HubAccessibilityService.isRunning,
            LanguageRepository.language
        ) { snapshot, serviceRunning, lang ->
            val strings = AppStrings.forLanguage(lang)
            val requirements = buildRequirements(context, serviceRunning, strings)
            val remaining = FacebookUsageRepository.formatDuration(snapshot.remainingSeconds)
            val used = FacebookUsageRepository.formatDuration(snapshot.usedSecondsToday)
            val statusBadge = when {
                !snapshot.enabled -> strings.fbStatusOff
                !PermissionHelper.isAccessibilityServiceEnabled(context) -> strings.fbStatusNeedsAcc
                snapshot.isLimitReached -> strings.fbStatusBlocked
                snapshot.currentlyOnFacebook -> strings.fbStatusActiveNow
                else -> strings.fbStatusProtected(remaining)
            }
            val summary = if (snapshot.isLimitReached) {
                strings.fbSummaryBlocked(used, snapshot.dailyLimitMinutes)
            } else {
                strings.fbSummaryUsed(used, snapshot.dailyLimitMinutes, snapshot.lastDetectedSource)
            }
            FeatureUiState(
                isEnabled = snapshot.enabled,
                isActiveNow = snapshot.currentlyOnFacebook || snapshot.isLimitReached,
                statusBadge = statusBadge,
                summaryText = summary,
                requirements = requirements
            )
        }
    }

    private fun buildRequirements(
        context: Context,
        serviceRunning: Boolean,
        strings: AppStrings
    ): List<RequirementCheck> {
        val accessibilityOk = serviceRunning || PermissionHelper.isAccessibilityServiceEnabled(context)
        val overlayOk = PermissionHelper.canDrawOverlays(context)
        return listOf(
            RequirementCheck(
                id = "accessibility",
                title = strings.fbReqAccTitle,
                description = strings.fbReqAccDesc,
                isSatisfied = accessibilityOk,
                isRequired = true,
                actionLabel = strings.fbReqAccBtn,
                onFixClick = { PermissionHelper.openAccessibilitySettings(it) }
            ),
            RequirementCheck(
                id = "overlay",
                title = strings.fbReqOverlayTitle,
                description = strings.fbReqOverlayDesc,
                isSatisfied = overlayOk,
                isRequired = false,
                actionLabel = strings.fbReqOverlayBtn,
                onFixClick = { PermissionHelper.openOverlaySettings(it) }
            )
        )
    }

    @Composable
    override fun SettingsContent(context: Context) {
        val snapshot by FacebookUsageRepository.state.collectAsState()
        val strings = LocalAppStrings.current
        val progress = (snapshot.usedSecondsToday.toFloat() / snapshot.dailyLimitSeconds.coerceAtLeast(1))
            .coerceIn(0f, 1f)
        val minLimit = FacebookUsageRepository.MIN_DAILY_LIMIT_MINUTES
        val maxLimit = FacebookUsageRepository.MAX_DAILY_LIMIT_MINUTES

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                containerColor = TransitPalette.elevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = strings.fbUsedTodayCard(
                            FacebookUsageRepository.formatDuration(snapshot.usedSecondsToday),
                            snapshot.dailyLimitMinutes
                        ),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = TransitPalette.accent,
                        trackColor = TransitPalette.elevated
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.fbRemainingHint(FacebookUsageRepository.formatDuration(snapshot.remainingSeconds)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (snapshot.lastDetectedSource.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.fbLastDetectedPrefix(snapshot.lastDetectedSource),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = strings.fbDailyLimitSlider(snapshot.dailyLimitMinutes),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = snapshot.dailyLimitMinutes.toFloat(),
                        onValueChange = {
                            FacebookUsageRepository.setDailyLimitMinutes(context, it.roundToInt())
                        },
                        valueRange = minLimit.toFloat()..maxLimit.toFloat(),
                        steps = maxLimit - minLimit - 1,
                        colors = SliderDefaults.colors(
                            thumbColor = TransitPalette.accent,
                            activeTrackColor = TransitPalette.accent,
                            inactiveTrackColor = TransitPalette.elevated,
                            activeTickColor = TransitPalette.white,
                            inactiveTickColor = TransitPalette.line
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = strings.fbIncludeMessengerTitle,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = strings.fbIncludeMessengerDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = snapshot.includeMessengerApp,
                            onCheckedChange = {
                                FacebookUsageRepository.setIncludeMessengerApp(context, it)
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = strings.fbLimitSentReelsTitle,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = strings.fbLimitSentReelsDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = snapshot.limitMessengerSentReels,
                            onCheckedChange = {
                                FacebookUsageRepository.setLimitMessengerSentReels(context, it)
                            }
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.fbChannelsTitle, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = strings.fbChannelsBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
