package com.example.custom.features.yerushamim

import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.custom.core.plugin.FeatureCategory
import com.example.custom.core.plugin.FeatureMetadata
import com.example.custom.core.plugin.FeaturePlugin
import com.example.custom.core.plugin.FeatureUiState
import com.example.custom.core.plugin.RequirementCheck
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus
import com.example.custom.features.shabbat.ShabbatRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.custom.ui.theme.TransitCard as Card
import com.example.custom.ui.theme.TransitShape

object YerushamimLimiterFeature : FeaturePlugin {

    private const val TAG = "YerushamimLimiter"
    private const val PREFS_NAME = "yerushamim_limiter_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val TARGET_PACKAGE = "com.yerushamim"
    private val notificationSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notificationSyncMutex = Mutex()
    private val uiState = MutableStateFlow<FeatureUiState?>(null)

    @Volatile
    private var cachedYerushamimPackage: String? = null

    private const val JERUSALEM_LAT = 31.7683
    private const val JERUSALEM_LNG = 35.2137
    private const val JERUSALEM_RADIUS_METERS = 20_000f // 20 km

    override val metadata = FeatureMetadata(
        id = "yerushamim_limiter",
        title = "השתקת ירושמיים מחוץ לירושלים",
        subtitle = "מכבה אוטומטית התראות מאפליקציית 'ירושמיים' כשאינך נמצא באזור ירושלים",
        category = FeatureCategory.UTILITY,
        icon = Icons.Rounded.CloudOff
    )

    override fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    override fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        uiState.value = uiState.value?.let { current ->
            val inJerusalem = isUserInJerusalem(context)
            current.copy(
                isEnabled = enabled,
                isActiveNow = enabled && !inJerusalem,
                statusBadge = statusBadge(enabled, inJerusalem),
                summaryText = statusSummary(enabled, inJerusalem)
            )
        }
        val appContext = context.applicationContext
        notificationSyncScope.launch {
            notificationSyncMutex.withLock {
                val shouldMute = isEnabled(appContext) && !isUserInJerusalem(appContext)
                val pkg = findYerushamimPackage(appContext)
                val mode = if (shouldMute) "ignore" else "allow"
                val result = ShizukuHelper.runShellCommand(
                    appContext,
                    "appops set $pkg POST_NOTIFICATION $mode"
                )
                if (result?.isSuccess != true) {
                    Log.e(
                        TAG,
                        "Could not set notifications for $pkg to $mode" +
                            (result?.let { " (exit code ${it.exitCode})" } ?: " (Shizuku unavailable)")
                    )
                }
            }
        }
    }

    private fun findYerushamimPackage(context: Context): String {
        cachedYerushamimPackage?.let { return it }
        val pm = context.packageManager
        val installed = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        for (app in installed) {
            val pkg = app.packageName
            val label = runCatching { pm.getApplicationLabel(app).toString().lowercase() }.getOrDefault("")
            if (pkg.contains("yerushamim") || pkg.contains("ירושמיים") || label.contains("ירושמיים") || label.contains("yerushamim")) {
                cachedYerushamimPackage = pkg
                return pkg
            }
        }
        cachedYerushamimPackage = TARGET_PACKAGE
        return TARGET_PACKAGE
    }

    fun isUserInJerusalem(context: Context): Boolean {
        val cfg = ShabbatRepository.load(context)
        val lat = cfg.latitude ?: return true
        val lng = cfg.longitude ?: return true
        val results = FloatArray(1)
        Location.distanceBetween(
            lat,
            lng,
            JERUSALEM_LAT,
            JERUSALEM_LNG,
            results
        )
        return results[0] <= JERUSALEM_RADIUS_METERS
    }

    override fun observeUiState(context: Context): Flow<FeatureUiState> {
        if (uiState.value == null) {
            uiState.value = createUiState(context)
        }
        return uiState.filterNotNull()
    }

    private fun createUiState(context: Context): FeatureUiState {
        val enabled = isEnabled(context)
        val inJerusalem = isUserInJerusalem(context)
        val shizukuReady = ShizukuHelper.refreshStatus() == ShizukuStatus.READY

        return FeatureUiState(
            isEnabled = enabled,
            isActiveNow = enabled && !inJerusalem,
            statusBadge = statusBadge(enabled, inJerusalem),
            summaryText = statusSummary(enabled, inJerusalem),
            requirements = listOf(
                RequirementCheck(
                    id = "shizuku",
                    title = "הרשאת Shizuku (לשליטה בהתראות)",
                    description = "נדרש כדי לכבות ולהדליק התראות של אפליקציות ברקע.",
                    isSatisfied = shizukuReady,
                    isRequired = true,
                    actionLabel = "חיבור Shizuku",
                    onFixClick = { ShizukuHelper.requestPermission() }
                )
            )
        )
    }

    private fun statusBadge(enabled: Boolean, inJerusalem: Boolean): String =
        if (!enabled) "כבוי" else if (inJerusalem) "בירושלים (התראות פעילות)" else "מחוץ לירושלים (התראות מושתקות)"

    private fun statusSummary(enabled: Boolean, inJerusalem: Boolean): String =
        if (!enabled) "" else if (inJerusalem) {
            "אתה נמצא באזור ירושלים — ההתראות של ירושמיים פתוחות."
        } else {
            "אתה מחוץ לירושלים — ההתראות של ירושמיים מושתקות אוטומטית."
        }

    @Composable
    override fun SettingsContent(context: Context) {
        val inJerusalem = isUserInJerusalem(context)
        val pkg = cachedYerushamimPackage ?: TARGET_PACKAGE

        Card(
            shape = TransitShape,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "סטטוס מיקום וסינון התראות",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (inJerusalem) "📍 אתה נמצא כרגע באזור ירושלים (התראות 'ירושמיים' מותרות)." else "📍 אתה נמצא מחוץ לירושלים (התראות 'ירושמיים' מושתקות אוטומטית).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (inJerusalem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "חבילת אפליקציה מזוהה: $pkg",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
