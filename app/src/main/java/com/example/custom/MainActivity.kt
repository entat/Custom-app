package com.example.custom

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.custom.core.i18n.AppLanguage
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.core.i18n.LocalAppStrings
import com.example.custom.core.plugin.FeaturePlugin
import com.example.custom.core.plugin.FeatureRegistry
import com.example.custom.core.plugin.FeatureUiState
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.features.shabbat.ShabbatLocationProvider
import com.example.custom.features.shabbat.ShabbatScheduler
import com.example.custom.ui.onboarding.OnboardingPrefs
import com.example.custom.ui.onboarding.OnboardingWizardDialog
import com.example.custom.ui.theme.CustomHubTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguageRepository.load(this)
        enableEdgeToEdge()
        setContent {
            CustomHubTheme {
                val currentLang by LanguageRepository.language.collectAsState()
                val strings = remember(currentLang) { AppStrings.forLanguage(currentLang) }
                val layoutDir = remember(currentLang) { LanguageRepository.layoutDirection(currentLang) }

                CompositionLocalProvider(
                    LocalLayoutDirection provides layoutDir,
                    LocalAppStrings provides strings
                ) {
                    CustomHubApp(currentLanguage = currentLang)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomHubApp(currentLanguage: AppLanguage) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var selectedFeatureId by rememberSaveable { mutableStateOf<String?>(null) }
    var resumeTrigger by remember { mutableIntStateOf(0) }
    var showOnboarding by rememberSaveable {
        mutableStateOf(!OnboardingPrefs.isCompleted(context))
    }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ShizukuHelper.refreshStatus()
                resumeTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            scope.launch {
                ShabbatLocationProvider.refreshAndSaveLocation(context)
                ShabbatScheduler.scheduleAll(context)
            }
        }
        resumeTrigger++
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        resumeTrigger++
    }

    val selectedPlugin = selectedFeatureId?.let { FeatureRegistry.findById(it) }

    BackHandler(enabled = selectedPlugin != null) {
        selectedFeatureId = null
    }

    val launchRuntimePermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
        runtimePermissionLauncher.launch(perms)
    }

    val launchBackgroundLocation: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    if (showOnboarding) {
        OnboardingWizardDialog(
            resumeTrigger = resumeTrigger,
            onRequestRuntimePermissions = launchRuntimePermissions,
            onRequestBackgroundLocation = launchBackgroundLocation,
            onDismissSessionOnly = { showOnboarding = false },
            onComplete = {
                OnboardingPrefs.setCompleted(context, true)
                showOnboarding = false
            }
        )
    }

    if (showSettings) {
        AppSettingsDialog(
            currentLanguage = currentLanguage,
            onSelectLanguage = { lang ->
                LanguageRepository.setLanguage(context, lang)
            },
            onOpenSetupGuide = {
                showSettings = false
                showOnboarding = true
            },
            onDismiss = { showSettings = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = selectedPlugin?.localizedTitle(strings) ?: strings.appName,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (selectedPlugin != null) {
                        IconButton(onClick = { selectedFeatureId = null }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showOnboarding = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = strings.setupGuide
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = strings.settingsTitle
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (selectedPlugin == null) {
            DashboardScreen(
                modifier = Modifier.padding(innerPadding),
                resumeTrigger = resumeTrigger,
                onRequestRuntimePermissions = launchRuntimePermissions,
                onRequestBackgroundLocation = launchBackgroundLocation,
                onFeatureClick = { selectedFeatureId = it.metadata.id }
            )
        } else {
            FeatureDetailScreen(
                plugin = selectedPlugin,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

@Composable
private fun AppSettingsDialog(
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenSetupGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val options = listOf(
        AppLanguage.HEBREW to strings.languageHebrew,
        AppLanguage.ENGLISH to strings.languageEnglish,
        AppLanguage.SYSTEM to strings.languageSystem
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Language, contentDescription = null) },
        title = {
            Text(strings.settingsTitle, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.languageSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                options.forEach { (lang, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLanguage(lang) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentLanguage == lang,
                            onClick = { onSelectLanguage(lang) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onOpenSetupGuide,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.setupGuide)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close)
            }
        }
    )
}

@Composable
private fun DashboardScreen(
    modifier: Modifier = Modifier,
    resumeTrigger: Int,
    onRequestRuntimePermissions: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onFeatureClick: (FeaturePlugin) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val needsRuntimePerms = remember(resumeTrigger) {
        !PermissionHelper.hasLocationPermission(context) ||
            !PermissionHelper.hasNotificationPermission(context)
    }
    val needsBackgroundLoc = remember(resumeTrigger) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            PermissionHelper.hasLocationPermission(context) &&
            !PermissionHelper.hasBackgroundLocationPermission(context)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (needsRuntimePerms || needsBackgroundLoc) {
            item(key = "permissions_banner") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.recommendedPermsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.recommendedPermsBody,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (needsRuntimePerms) {
                                Button(onClick = onRequestRuntimePermissions) {
                                    Text(strings.grantLocAndNotif)
                                }
                            }
                            if (needsBackgroundLoc) {
                                OutlinedButton(onClick = onRequestBackgroundLocation) {
                                    Text(strings.backgroundLocBtn)
                                }
                            }
                        }
                    }
                }
            }
        }

        items(FeatureRegistry.plugins, key = { it.metadata.id }) { plugin ->
            FeatureSummaryCard(
                plugin = plugin,
                onClick = { onFeatureClick(plugin) }
            )
        }

        item(key = "modular_hint") {
            Surface(
                tonalElevation = 1.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = strings.modularHintTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.modularHintBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureSummaryCard(
    plugin: FeaturePlugin,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val initial = remember(plugin.metadata.id) {
        FeatureUiState(
            isEnabled = plugin.isEnabled(context),
            isActiveNow = false,
            statusBadge = "",
            summaryText = ""
        )
    }
    val uiState by plugin.observeUiState(context).collectAsState(initial = initial)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = plugin.metadata.icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plugin.localizedTitle(strings),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = strings.categoryTitle(plugin.metadata.category),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.isEnabled,
                    onCheckedChange = { plugin.setEnabled(context, it) }
                )
            }

            Text(
                text = plugin.localizedSubtitle(strings),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = onClick,
                    label = { Text(uiState.statusBadge.ifBlank { strings.activeDefaultBadge }) }
                )
                if (uiState.missingRequiredCount > 0) {
                    AssistChip(
                        onClick = onClick,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(strings.missingRequirements(uiState.missingRequiredCount)) }
                    )
                }
            }

            if (uiState.summaryText.isNotBlank()) {
                Text(
                    text = uiState.summaryText,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun FeatureDetailScreen(
    plugin: FeaturePlugin,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val initial = remember(plugin.metadata.id) {
        FeatureUiState(
            isEnabled = plugin.isEnabled(context),
            isActiveNow = false,
            statusBadge = "",
            summaryText = ""
        )
    }
    val uiState by plugin.observeUiState(context).collectAsState(initial = initial)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (uiState.isEnabled) strings.featureEnabledLabel else strings.featureDisabledLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = uiState.statusBadge,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Switch(
                    checked = uiState.isEnabled,
                    onCheckedChange = { plugin.setEnabled(context, it) }
                )
            }
        }

        if (uiState.requirements.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.systemRequirementsTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    uiState.requirements.forEach { req ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (req.isSatisfied) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (req.isSatisfied) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    req.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!req.isSatisfied) {
                                OutlinedButton(onClick = { req.onFixClick(context) }) {
                                    Text(req.actionLabel)
                                }
                            }
                        }
                    }
                }
            }
        }

        plugin.SettingsContent(context)
    }
}
