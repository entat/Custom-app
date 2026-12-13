package com.example.custom.core.plugin

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate
import com.example.custom.core.i18n.AppStrings
import kotlinx.coroutines.flow.Flow

enum class FeatureCategory(val hebrewTitle: String) {
    WELLBEING("איזון וזמן מסך"),
    AUTOMATION("אוטומציה ומצבים"),
    UTILITY("כלים")
}

data class FeatureMetadata(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: FeatureCategory,
    val icon: ImageVector
)

data class RequirementCheck(
    val id: String,
    val title: String,
    val description: String,
    val isSatisfied: Boolean,
    val isRequired: Boolean = true,
    val actionLabel: String = "הגדר",
    val onFixClick: (Context) -> Unit
)

data class FeatureUiState(
    val isEnabled: Boolean,
    val isActiveNow: Boolean,
    val statusBadge: String,
    val summaryText: String,
    val requirements: List<RequirementCheck> = emptyList()
) {
    val missingRequiredCount: Int
        get() = requirements.count { it.isRequired && !it.isSatisfied }
}

/**
 * Contract for any modular feature in Custom Hub.
 *
 * To add a new feature:
 * 1. Implement [FeaturePlugin] in its own package under `features/<name>/`.
 * 2. Register an instance in [FeatureRegistry.plugins].
 */
interface FeaturePlugin {
    val metadata: FeatureMetadata

    /** Whether the dashboard/detail screens may expose an in-app enable switch. */
    val allowsInAppToggle: Boolean get() = true

    fun localizedTitle(strings: AppStrings): String = metadata.title

    fun localizedSubtitle(strings: AppStrings): String = metadata.subtitle

    fun isEnabled(context: Context): Boolean

    fun setEnabled(context: Context, enabled: Boolean)

    fun observeUiState(context: Context): Flow<FeatureUiState>

    fun onAppStart(context: Context) {}

    fun onSystemReschedule(context: Context) {}

    fun createAccessibilityDelegate(context: Context): AccessibilityFeatureDelegate? = null

    @Composable
    fun SettingsContent(context: Context)
}
