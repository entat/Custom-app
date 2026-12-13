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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.roundToInt

object FacebookLimiterFeature : FeaturePlugin {

    const val FEATURE_ID = "facebook_limiter"

    override val metadata = FeatureMetadata(
        id = FEATURE_ID,
        title = "הגבלת פייסבוק יומית",
        subtitle = "מגביל כניסה לפייסבוק ל-10 דקות ביום דרך האפליקציה, כל דפדפן, Custom Tabs ו-WebView (כולל Messenger)",
        category = FeatureCategory.WELLBEING,
        icon = Icons.Rounded.Shield
    )

    override fun isEnabled(context: Context): Boolean =
        FacebookUsageRepository.load(context).enabled

    override fun setEnabled(context: Context, enabled: Boolean) {
        FacebookUsageRepository.setEnabled(context, enabled)
    }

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
            HubAccessibilityService.isRunning
        ) { snapshot, serviceRunning ->
            val requirements = buildRequirements(context, serviceRunning)
            val remaining = FacebookUsageRepository.formatDuration(snapshot.remainingSeconds)
            val used = FacebookUsageRepository.formatDuration(snapshot.usedSecondsToday)
            val statusBadge = when {
                !snapshot.enabled -> "כבוי"
                !PermissionHelper.isAccessibilityServiceEnabled(context) -> "דורש שירות נגישות"
                snapshot.isLimitReached -> "נחסם להיום"
                snapshot.currentlyOnFacebook -> "פעיל כעת"
                else -> "מוגן ($remaining נותרו)"
            }
            val summary = if (snapshot.isLimitReached) {
                "נוצלו $used מתוך ${snapshot.dailyLimitMinutes}:00 דקות — פייסבוק חסום עד חצות"
            } else {
                "שימוש היום: $used / ${snapshot.dailyLimitMinutes}:00 דקות" +
                    if (snapshot.lastDetectedSource.isNotBlank()) " • זוהה לאחרונה: ${snapshot.lastDetectedSource}" else ""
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

    private fun buildRequirements(context: Context, serviceRunning: Boolean): List<RequirementCheck> {
        val accessibilityOk = serviceRunning || PermissionHelper.isAccessibilityServiceEnabled(context)
        val overlayOk = PermissionHelper.canDrawOverlays(context)
        return listOf(
            RequirementCheck(
                id = "accessibility",
                title = "שירות נגישות (Accessibility)",
                description = "נדרש כדי לזהות פייסבוק באפליקציה, בכל דפדפן, ב-Custom Tabs וב-WebView של Messenger ואפליקציות אחרות.",
                isSatisfied = accessibilityOk,
                isRequired = true,
                actionLabel = "פתח נגישות",
                onFixClick = { PermissionHelper.openAccessibilitySettings(it) }
            ),
            RequirementCheck(
                id = "overlay",
                title = "הרשאת תצוגה מעל אפליקציות",
                description = "מאפשר להציג מסך חסימה מיידי מעל כל אפליקציה או דפדפן כשהזמן נגמר.",
                isSatisfied = overlayOk,
                isRequired = false,
                actionLabel = "אשר תצוגה מעל",
                onFixClick = { PermissionHelper.openOverlaySettings(it) }
            )
        )
    }

    @Composable
    override fun SettingsContent(context: Context) {
        val snapshot by FacebookUsageRepository.state.collectAsState()
        val progress = (snapshot.usedSecondsToday.toFloat() / snapshot.dailyLimitSeconds.coerceAtLeast(1))
            .coerceIn(0f, 1f)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "שימוש היום: ${FacebookUsageRepository.formatDuration(snapshot.usedSecondsToday)} מתוך ${snapshot.dailyLimitMinutes}:00 דקות",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "נותרו ${FacebookUsageRepository.formatDuration(snapshot.remainingSeconds)} להיום • מתאפס אוטומטית בחצות",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (snapshot.lastDetectedSource.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "מקור זיהוי אחרון: ${snapshot.lastDetectedSource}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "מגבלה יומית: ${snapshot.dailyLimitMinutes} דקות",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = snapshot.dailyLimitMinutes.toFloat(),
                        onValueChange = {
                            FacebookUsageRepository.setDailyLimitMinutes(context, it.roundToInt())
                        },
                        valueRange = 1f..60f,
                        steps = 58
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "ספור וחֲסום גם את אפליקציית Messenger עצמה",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "כשהמתג כבוי: צ'אטים ב-Messenger מותרים, אבל כל קישור לפייסבוק שנפתח בדפדפן הפנימי של Messenger עדיין נספר ונחסם.",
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
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ערוצי הגנה פעילים", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "• אפליקציות Facebook, Facebook Lite, Business Suite, Workplace\n" +
                            "• כל הדפדפנים (Chrome, Firefox, Samsung Internet, Edge, Brave, Opera, DuckDuckGo ועוד) כולל גלישה בסתר\n" +
                            "• דפדפנים פנימיים (Chrome Custom Tabs ו-WebView) בתוך Messenger, WhatsApp, Telegram, Instagram, Gmail ואפליקציות אחרות\n" +
                            "• אפליקציות WebAPK / PWA שהותקנו למסך הבית וחלונות מפוצלים (Split-Screen)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = { FacebookUsageRepository.resetTodayForTestingOrManualClear(context) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("איפוס מונה היום (לבדיקה)")
            }
        }
    }
}
