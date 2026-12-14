package com.example.custom

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.custom.core.system.AppUpdateChecker
import com.example.custom.core.system.GitHubReleaseInfo
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.UpdateCheckWorker
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.features.shabbat.ShabbatLocationProvider
import com.example.custom.features.shabbat.ShabbatScheduler
import com.example.custom.ui.onboarding.OnboardingPrefs
import com.example.custom.ui.onboarding.OnboardingWizardDialog
import com.example.custom.ui.theme.CustomHubTheme
import com.example.custom.ui.theme.TransitCard as Card
import com.example.custom.ui.theme.TransitCard as ElevatedCard
import com.example.custom.ui.theme.TransitPalette
import com.example.custom.ui.theme.TransitSwitch as Switch
import com.example.custom.ui.theme.TransitShape
import com.example.custom.ui.theme.TransitButton as Button
import com.example.custom.ui.theme.TransitOutlinedButton as OutlinedButton
import com.example.custom.ui.theme.TransitTextButton as TextButton
import com.example.custom.ui.theme.TransitRadioButton as RadioButton
import com.example.custom.ui.theme.TransitIconButton as IconButton
import com.example.custom.ui.theme.TransitLineTab
import com.example.custom.ui.theme.TransitStatusBadge
import com.example.custom.ui.theme.transitBottomRule
import com.example.custom.ui.theme.transitBevelBorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private var updateOpenRequest by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UpdateCheckWorker.ACTION_SHOW_UPDATE) updateOpenRequest++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguageRepository.load(this)
        com.example.custom.ui.theme.ThemePrefs.load(this)
        enableEdgeToEdge()
        setContent {
            val themeMode by com.example.custom.ui.theme.ThemePrefs.themeMode.collectAsState()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                1 -> false
                2 -> true
                else -> systemDark
            }

            CustomHubTheme(darkTheme = darkTheme) {
                val currentLang by LanguageRepository.language.collectAsState()
                val strings = remember(currentLang) { AppStrings.forLanguage(currentLang) }
                val layoutDir = remember(currentLang) { LanguageRepository.layoutDirection(currentLang) }

                CompositionLocalProvider(
                    LocalLayoutDirection provides layoutDir,
                    LocalAppStrings provides strings
                ) {
                    CustomHubApp(currentLanguage = currentLang, updateOpenRequest = updateOpenRequest)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomHubApp(currentLanguage: AppLanguage, updateOpenRequest: Int = 0) {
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
    var updateInfo by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var downloadedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var downloadedTag by rememberSaveable { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var updateFailed by remember { mutableStateOf(false) }

    LaunchedEffect(updateOpenRequest) {
        if (!downloading) {
            val release = AppUpdateChecker.checkForUpdate(context)
            updateInfo = release
            if (release != null) {
                val cachedFile = AppUpdateChecker.findDownloadedUpdate(context, release)
                downloadedPath = cachedFile?.path
                downloadedTag = cachedFile?.let { release.tagName }
            }
        }
    }

    updateInfo?.let { release ->
        val readyFile = downloadedPath?.takeIf { downloadedTag == release.tagName }
            ?.let { File(it) }?.takeIf { it.isFile }
        AlertDialog(
            onDismissRequest = { if (!downloading) updateInfo = null },
            modifier = Modifier.transitBevelBorder(),
            shape = TransitShape,
            containerColor = TransitPalette.surface,
            titleContentColor = TransitPalette.ink,
            textContentColor = TransitPalette.ink,
            tonalElevation = 0.dp,
            title = { Text(strings.updateAvailableTitle, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    when {
                        updateFailed -> strings.updateFailed
                        readyFile != null -> strings.updateDownloadedBody(release.tagName)
                        else -> strings.updateAvailableBody(release.tagName)
                    }
                )
            },
            confirmButton = {
                Button(enabled = !downloading, onClick = {
                    updateFailed = false
                    val file = readyFile
                    if (file == null) {
                        downloading = true
                        scope.launch {
                            try {
                                downloadedPath = AppUpdateChecker.downloadUpdate(context, release).path
                                downloadedTag = release.tagName
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                updateFailed = true
                            } finally {
                                downloading = false
                            }
                        }
                    } else {
                        try {
                            if (AppUpdateChecker.canInstallUpdates(context)) {
                                AppUpdateChecker.openInstaller(context, file)
                                updateInfo = null
                            } else {
                                context.startActivity(AppUpdateChecker.createInstallPermissionIntent(context))
                            }
                        } catch (_: Exception) {
                            updateFailed = true
                        }
                    }
                }) {
                    Text(when {
                        downloading -> strings.updateDownloading
                        readyFile != null -> strings.updateInstall
                        else -> strings.downloadUpdateBtn
                    })
                }
            },
            dismissButton = {
                TextButton(enabled = !downloading, onClick = { updateInfo = null }) {
                    Text(strings.close)
                }
            }
        )
    }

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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                modifier = Modifier.transitBottomRule(),
                title = {
                    if (selectedPlugin == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.transitBevelBorder(),
                                shape = TransitShape,
                                color = TransitPalette.elevated
                            ) {
                                Text(
                                    text = "#101",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TransitPalette.accent
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.appName,
                                fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.titleLarge,
                                color = TransitPalette.ink
                            )
                        }
                    } else {
                        Text(
                            text = selectedPlugin.localizedTitle(strings),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                ),
                navigationIcon = {
                    if (selectedPlugin != null) {
                        IconButton(onClick = { selectedFeatureId = null }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    } else {
                        Surface(
                            shape = TransitShape,
                            color = TransitPalette.accent,
                            modifier = Modifier
                                .padding(start = 12.dp, end = 4.dp)
                                .size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = TransitPalette.white
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showOnboarding = true }) {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TransitPalette.screen)
                .padding(innerPadding)
        ) {
            if (selectedPlugin == null) {
                DashboardScreen(
                    resumeTrigger = resumeTrigger,
                    onRequestRuntimePermissions = launchRuntimePermissions,
                    onRequestBackgroundLocation = launchBackgroundLocation,
                    onFeatureClick = { selectedFeatureId = it.metadata.id }
                )
            } else {
                FeatureDetailScreen(plugin = selectedPlugin)
            }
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
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val themeMode by com.example.custom.ui.theme.ThemePrefs.themeMode.collectAsState()

    val langOptions = listOf(
        AppLanguage.HEBREW to strings.languageHebrew,
        AppLanguage.ENGLISH to strings.languageEnglish,
        AppLanguage.SYSTEM to strings.languageSystem
    )

    val themeOptions = listOf(
        0 to strings.themeSystem,
        1 to strings.themeLight,
        2 to strings.themeDark
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.transitBevelBorder(),
        shape = TransitShape,
        containerColor = TransitPalette.surface,
        titleContentColor = TransitPalette.ink,
        textContentColor = TransitPalette.ink,
        tonalElevation = 0.dp,
        icon = {
            Surface(
                shape = TransitShape,
                color = TransitPalette.accent,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = TransitPalette.white
                    )
                }
            }
        },
        title = {
            Text(strings.settingsTitle, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsSectionCard(
                    icon = Icons.Rounded.Language,
                    title = strings.languageSectionTitle,
                    initiallyExpanded = true
                ) {
                    langOptions.forEach { (lang, label) ->
                        SettingsChoiceRow(
                            label = label,
                            selected = currentLanguage == lang,
                            onClick = { onSelectLanguage(lang) }
                        )
                    }
                }

                SettingsSectionCard(
                    icon = Icons.Rounded.Info,
                    title = strings.themeSectionTitle
                ) {
                    themeOptions.forEach { (mode, label) ->
                        SettingsChoiceRow(
                            label = label,
                            selected = themeMode == mode,
                            onClick = { com.example.custom.ui.theme.ThemePrefs.setThemeMode(context, mode) }
                        )
                    }
                }

                SettingsSectionCard(
                    icon = Icons.Rounded.Extension,
                    title = if (LanguageRepository.isHebrew(currentLanguage)) "רעיונות לפיצ׳רים" else "Feature ideas"
                ) {
                    com.example.custom.core.settings.FeatureIdeasSettings()
                }

                SettingsSectionCard(
                    icon = Icons.Rounded.Extension,
                    title = if (LanguageRepository.isHebrew(currentLanguage)) "גיבוי ושחזור" else "Backup and restore"
                ) {
                    com.example.custom.core.backup.SettingsBackupControls()
                }

                OutlinedButton(
                    onClick = onOpenSetupGuide,
                    modifier = Modifier.fillMaxWidth(),
                    shape = TransitShape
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
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    initiallyExpanded: Boolean = false,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        containerColor = TransitPalette.elevated
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (expanded) content()
        }
    }
}

@Composable
private fun SettingsChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (needsRuntimePerms || needsBackgroundLoc) {
            item(key = "permissions_banner") {
                Card(containerColor = TransitPalette.elevated) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.recommendedPermsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = strings.recommendedPermsBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (needsRuntimePerms) {
                                Button(
                                    onClick = onRequestRuntimePermissions,
                                    shape = TransitShape
                                ) {
                                    Text(strings.grantLocAndNotif)
                                }
                            }
                            if (needsBackgroundLoc) {
                                OutlinedButton(
                                    onClick = onRequestBackgroundLocation,
                                    shape = TransitShape
                                ) {
                                    Text(strings.backgroundLocBtn)
                                }
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(FeatureRegistry.plugins, key = { _, plugin -> plugin.metadata.id }) { index, plugin ->
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TransitLineTab(
                        label = "${strings.categoryTitle(plugin.metadata.category)}  LINE ${(index + 1).toString().padStart(2, '0')}"
                    )
                }
                FeatureSummaryCard(
                    plugin = plugin,
                    onClick = { onFeatureClick(plugin) }
                )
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
    var showInfo by rememberSaveable { mutableStateOf(false) }

    val initial = remember(plugin.metadata.id) {
        FeatureUiState(
            isEnabled = plugin.isEnabled(context),
            isActiveNow = false,
            statusBadge = "",
            summaryText = ""
        )
    }
    val uiState by plugin.observeUiState(context).collectAsState(initial = initial)

    ElevatedCard(
        containerColor = TransitPalette.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = featureBadgeColor(plugin, uiState.isEnabled),
                    modifier = Modifier
                        .size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (plugin.metadata.id == "facebook_limiter") {
                            Text(
                                text = "f",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Black,
                                color = if (uiState.isEnabled) TransitPalette.white else TransitPalette.muted
                            )
                        } else {
                            Icon(
                                imageVector = plugin.metadata.icon,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = if (uiState.isEnabled) TransitPalette.white else TransitPalette.ink
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plugin.localizedTitle(strings),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.categoryTitle(plugin.metadata.category),
                        style = MaterialTheme.typography.labelSmall,
                        color = TransitPalette.muted
                    )
                }

                // Info toggle button
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clickable { showInfo = !showInfo },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Info",
                        tint = if (showInfo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Switch(
                    checked = plugin.allowsInAppToggle &&
                        uiState.isEnabled &&
                        uiState.missingRequiredCount == 0,
                    enabled = plugin.allowsInAppToggle && uiState.missingRequiredCount == 0,
                    onCheckedChange = if (plugin.allowsInAppToggle) {
                        { enabled -> plugin.setEnabled(context, enabled) }
                    } else {
                        null
                    }
                )
            }

            // Subtitle and summary shown ONLY when info button is clicked
            if (showInfo) {
                Text(
                    text = plugin.localizedSubtitle(strings),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (uiState.summaryText.isNotBlank()) {
                    Surface(
                        shape = TransitShape,
                        color = TransitPalette.elevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (uiState.missingRequiredCount > 0) {
                    TransitStatusBadge(
                        label = strings.missingRequirements(uiState.missingRequiredCount),
                        tone = TransitPalette.warning,
                        icon = Icons.Rounded.WarningAmber,
                        onClick = onClick
                    )
                }
                TransitStatusBadge(
                    label = uiState.statusBadge.ifBlank { strings.activeDefaultBadge },
                    tone = when {
                        uiState.missingRequiredCount > 0 -> TransitPalette.accent
                        uiState.isEnabled -> TransitPalette.active
                        else -> TransitPalette.muted
                    },
                    icon = when {
                        uiState.missingRequiredCount > 0 -> Icons.AutoMirrored.Rounded.ArrowBack
                        uiState.isEnabled -> Icons.Rounded.Check
                        else -> null
                    },
                    onClick = onClick
                )
            }
        }
    }
}

private fun featureBadgeColor(plugin: FeaturePlugin, enabled: Boolean) = when {
    !enabled -> TransitPalette.elevated
    plugin.metadata.id == "facebook_limiter" -> TransitPalette.warning
    plugin.metadata.id == "shabbat_mode" -> TransitPalette.active
    else -> TransitPalette.accent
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
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        ElevatedCard(
            shape = TransitShape,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (uiState.isEnabled) strings.featureEnabledLabel else strings.featureDisabledLabel,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = uiState.statusBadge,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Switch(
                    checked = plugin.allowsInAppToggle &&
                        uiState.isEnabled &&
                        uiState.missingRequiredCount == 0,
                    enabled = plugin.allowsInAppToggle && uiState.missingRequiredCount == 0,
                    onCheckedChange = if (plugin.allowsInAppToggle) {
                        { enabled -> plugin.setEnabled(context, enabled) }
                    } else {
                        null
                    }
                )
            }
        }

        val missingRequirements = uiState.requirements.filter { !it.isSatisfied }
        if (missingRequirements.isNotEmpty()) {
            Card(
                shape = TransitShape,
                containerColor = TransitPalette.elevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = strings.systemRequirementsTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    missingRequirements.forEach { req ->
                        Card(
                            shape = TransitShape,
                            containerColor = TransitPalette.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(req.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            req.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { req.onFixClick(context) },
                                    shape = TransitShape,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                {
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
