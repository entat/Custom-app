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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.custom.core.accessibility.HubAccessibilityService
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
                title = {
                    Text(
                        text = selectedPlugin?.localizedTitle(strings) ?: strings.appName,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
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
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .padding(start = 12.dp, end = 4.dp)
                                .size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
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
        val backgroundBrush = Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                MaterialTheme.colorScheme.background
            )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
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
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.languageSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                langOptions.forEach { (lang, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLanguage(lang) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentLanguage == lang,
                            onClick = { onSelectLanguage(lang) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.themeSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                themeOptions.forEach { (mode, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { com.example.custom.ui.theme.ThemePrefs.setThemeMode(context, mode) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = themeMode == mode,
                            onClick = { com.example.custom.ui.theme.ThemePrefs.setThemeMode(context, mode) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                com.example.custom.core.backup.SettingsBackupControls()

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenSetupGuide,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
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
    val serviceRunning by HubAccessibilityService.isRunning.collectAsState()

    val activeCount = remember(resumeTrigger) {
        FeatureRegistry.plugins.count { it.isEnabled(context) }
    }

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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Hero Overview Banner Card
        item(key = "hero_overview") {
            ElevatedCard(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = strings.appName,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "$activeCount / ${FeatureRegistry.plugins.size} ${strings.featureEnabledLabel}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (serviceRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(12.dp)
                        ) {}
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    if (serviceRunning) strings.activeDefaultBadge else strings.featureDisabledLabel,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    }
                }
            }
        }

        if (needsRuntimePerms || needsBackgroundLoc) {
            item(key = "permissions_banner") {
                Card(
                    shape = RoundedCornerShape(16.dp),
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
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(strings.grantLocAndNotif)
                                }
                            }
                            if (needsBackgroundLoc) {
                                OutlinedButton(
                                    onClick = onRequestBackgroundLocation,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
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
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (uiState.isEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = plugin.metadata.icon,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = if (uiState.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Info toggle button
                IconButton(onClick = { showInfo = !showInfo }) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Info",
                        tint = if (showInfo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (plugin.allowsInAppToggle) {
                    Switch(
                        checked = uiState.isEnabled,
                        onCheckedChange = { plugin.setEnabled(context, it) }
                    )
                }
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
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = onClick,
                    shape = RoundedCornerShape(8.dp),
                    label = { Text(uiState.statusBadge.ifBlank { strings.activeDefaultBadge }) }
                )
                if (uiState.missingRequiredCount > 0) {
                    AssistChip(
                        onClick = onClick,
                        shape = RoundedCornerShape(8.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            labelColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        label = { Text(strings.missingRequirements(uiState.missingRequiredCount)) }
                    )
                }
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
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        ElevatedCard(
            shape = RoundedCornerShape(24.dp),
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
                if (plugin.allowsInAppToggle) {
                    Switch(
                        checked = uiState.isEnabled,
                        onCheckedChange = { plugin.setEnabled(context, it) }
                    )
                }
            }
        }

        val missingRequirements = uiState.requirements.filter { !it.isSatisfied }
        if (missingRequirements.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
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
                            OutlinedButton(
                                onClick = { req.onFixClick(context) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(req.actionLabel)
                            }
                        }
                    }
                }
            }
        }

        plugin.SettingsContent(context)
    }
}
