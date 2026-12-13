package com.example.custom.features.night

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.example.custom.core.i18n.AppStrings
import java.util.Locale

enum class AppNightDisposition {
    ALWAYS_SYSTEM_SAFE, // Launchers, keyboards, SystemUI, Custom Hub, Settings
    ESSENTIAL_ALLOWED,  // Phone, SMS, Clock, Camera, Contacts, Maps, Health, Banking
    DISTRACTING_BLOCKED // Social, Video, Games, Browsers, News, Shopping, Chat
}

data class ClassifiedApp(
    val packageName: String,
    val label: String,
    val defaultDisposition: AppNightDisposition,
    val reason: String,
    val effectiveAllowed: Boolean,
    val isSystemSafeLocked: Boolean
)

object NightAppClassifier {

    private val systemSafeExactPackages = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "android"
    )

    private val essentialKeywords = listOf(
        "dialer", "phone", "telecom", "incallui", "contacts",
        "deskclock", "clock", "alarm", "calendar",
        "camera", "calculator", "mms", "messaging", "messages",
        "maps", "waze", "moovit", "transit",
        "health", "medical", "maccabi", "clalit", "meuhedet", "leumit",
        "bank", "leumi", "hapoalim", "discount", "mizrahi", "bit", "paybox",
        "authenticator", "password", "1password", "bitwarden", "keepass"
    )

    private val distractingKeywords = listOf(
        "facebook", "katana", "orca", "instagram", "tiktok", "musically",
        "snapchat", "twitter", "reddit", "pinterest", "threads", "tumblr",
        "youtube", "netflix", "disney", "spotify", "twitch", "hbo", "primevideo",
        "mako", "ynet", "walla", "kan", "reshet", "haaretz", "rotter",
        "whatsapp", "telegram", "discord", "viber", "wechat", "tinder", "bumble", "hinge",
        "chrome", "firefox", "sbrowser", "emmx", "brave", "opera", "duckduckgo",
        "vivaldi", "kiwi", "ucmobile", "yandex", "browser", "webapk",
        "aliexpress", "amazon", "ebay", "temu", "shein", "asos", "zara", "ksp",
        "supercell", "roblox", "mojang", "minecraft", "pubg", "brawlstars",
        "clash", "candy", "king", "gameloft", "zynga", "mihoyo", "genshin",
        "steam", "epicgames", "playgames", "solitaire", "chess"
    )

    fun isAlwaysSystemSafe(
        packageName: String,
        ownPackageName: String,
        launcherPackages: Set<String> = emptySet(),
        imePackages: Set<String> = emptySet()
    ): Boolean {
        if (packageName == ownPackageName) return true
        if (packageName in systemSafeExactPackages) return true
        if (packageName in launcherPackages || packageName in imePackages) return true
        val lower = packageName.lowercase(Locale.ROOT)
        return lower.contains("launcher") ||
            lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower.contains(".ime") ||
            lower == "com.google.android.gms"
    }

    fun classifyRuleBased(
        packageName: String,
        appLabel: String,
        androidCategory: Int,
        isGameFlag: Boolean,
        isSystemApp: Boolean,
        isBrowserIntentHandler: Boolean,
        isDialerOrSmsHandler: Boolean,
        ownPackageName: String,
        launcherPackages: Set<String> = emptySet(),
        imePackages: Set<String> = emptySet(),
        strings: AppStrings = AppStrings.Hebrew
    ): Pair<AppNightDisposition, String> {
        if (isAlwaysSystemSafe(packageName, ownPackageName, launcherPackages, imePackages)) {
            return AppNightDisposition.ALWAYS_SYSTEM_SAFE to strings.nightReasonSystemSafe
        }

        if (isDialerOrSmsHandler) {
            return AppNightDisposition.ESSENTIAL_ALLOWED to strings.nightReasonDialerSms
        }

        if (isBrowserIntentHandler) {
            return AppNightDisposition.DISTRACTING_BLOCKED to strings.nightReasonBrowser
        }

        if (isGameFlag || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && androidCategory == ApplicationInfo.CATEGORY_GAME)) {
            return AppNightDisposition.DISTRACTING_BLOCKED to strings.nightReasonGame
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (androidCategory) {
                ApplicationInfo.CATEGORY_SOCIAL ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to strings.nightReasonSocial
                ApplicationInfo.CATEGORY_VIDEO ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to strings.nightReasonVideo
                ApplicationInfo.CATEGORY_NEWS ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to strings.nightReasonNews
                ApplicationInfo.CATEGORY_AUDIO ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to strings.nightReasonAudio
                ApplicationInfo.CATEGORY_MAPS ->
                    return AppNightDisposition.ESSENTIAL_ALLOWED to strings.nightReasonMaps
            }
        }

        val combined = "${packageName.lowercase(Locale.ROOT)} ${appLabel.lowercase(Locale.ROOT)}"

        if (distractingKeywords.any { combined.contains(it) }) {
            val reason = when {
                combined.contains("facebook") || combined.contains("instagram") || combined.contains("tiktok") ||
                    combined.contains("twitter") || combined.contains("reddit") -> strings.nightReasonSocial
                combined.contains("youtube") || combined.contains("netflix") || combined.contains("spotify") ->
                    strings.nightReasonVideo
                combined.contains("chrome") || combined.contains("browser") || combined.contains("firefox") ->
                    strings.nightReasonBrowser
                combined.contains("whatsapp") || combined.contains("telegram") || combined.contains("discord") ||
                    combined.contains("orca") -> strings.nightReasonChat
                else -> strings.nightReasonDistracting
            }
            return AppNightDisposition.DISTRACTING_BLOCKED to reason
        }

        if (essentialKeywords.any { combined.contains(it) }) {
            return AppNightDisposition.ESSENTIAL_ALLOWED to strings.nightReasonEssential
        }

        return if (isSystemApp) {
            AppNightDisposition.ESSENTIAL_ALLOWED to strings.nightReasonSystemService
        } else {
            AppNightDisposition.DISTRACTING_BLOCKED to strings.nightReasonDefaultNonEssential
        }
    }

    fun scanInstalledApps(
        context: Context,
        config: NightModeConfig,
        strings: AppStrings = AppStrings.forContext(context)
    ): List<ClassifiedApp> {
        val pm = context.packageManager
        val launcherPkgs = navigationPackages(pm)
        val browserPkgs = queryPackagesForIntent(
            pm,
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE)
        )
        val dialerPkgs = queryPackagesForIntent(pm, Intent(Intent.ACTION_DIAL))
        val smsPkgs = queryPackagesForIntent(
            pm,
            Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:12345"))
        )
        val imePkgs = runCatching {
            val imm = context.getSystemService(InputMethodManager::class.java)
            imm?.enabledInputMethodList?.map { it.packageName }?.toSet().orEmpty()
        }.getOrDefault(emptySet())

        val launchablePkgs = queryPackagesForIntent(
            pm,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        )

        val apps = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        return apps
            .filter { appInfo ->
                appInfo.packageName != context.packageName &&
                    (appInfo.packageName in launchablePkgs ||
                        appInfo.packageName in browserPkgs ||
                        appInfo.packageName in dialerPkgs ||
                        appInfo.packageName in smsPkgs)
            }
            .map { appInfo ->
                val pkg = appInfo.packageName
                val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                @Suppress("DEPRECATION")
                val isGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                val category = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appInfo.category else -1

                val (disposition, reason) = classifyRuleBased(
                    packageName = pkg,
                    appLabel = label,
                    androidCategory = category,
                    isGameFlag = isGame,
                    isSystemApp = isSystem,
                    isBrowserIntentHandler = pkg in browserPkgs,
                    isDialerOrSmsHandler = pkg in dialerPkgs || pkg in smsPkgs,
                    ownPackageName = context.packageName,
                    launcherPackages = launcherPkgs,
                    imePackages = imePkgs,
                    strings = strings
                )

                val isLockedSafe = disposition == AppNightDisposition.ALWAYS_SYSTEM_SAFE || !NightBlockPolicy.canTarget(pkg in launchablePkgs)
                val effectiveAllowed = when {
                    isLockedSafe -> true
                    pkg in config.customAllowedPackages -> true
                    pkg in config.customBlockedPackages -> false
                    else -> disposition == AppNightDisposition.ESSENTIAL_ALLOWED
                }

                ClassifiedApp(
                    packageName = pkg,
                    label = label,
                    defaultDisposition = disposition,
                    reason = reason,
                    effectiveAllowed = effectiveAllowed,
                    isSystemSafeLocked = isLockedSafe
                )
            }
            .sortedWith(compareBy<ClassifiedApp> { it.effectiveAllowed }.thenBy { it.label.lowercase(Locale.ROOT) })
    }

    fun isPackageAllowedAtNight(
        context: Context,
        packageName: String,
        config: NightModeConfig
    ): Pair<Boolean, String> {
        if (packageName.isBlank()) return true to ""
        val strings = AppStrings.forContext(context)
        val pm = context.packageManager
        val launcherPkgs = navigationPackages(pm)
        val imePkgs = runCatching {
            context.getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList?.map { it.packageName }?.toSet().orEmpty()
        }.getOrDefault(emptySet())

        if (isAlwaysSystemSafe(packageName, context.packageName, launcherPkgs, imePkgs)) {
            return true to strings.nightReasonSystemSafe
        }
        val launchable = packageName in queryPackagesForIntent(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER))
        if (!NightBlockPolicy.canTarget(launchable)) {
            return true to strings.nightReasonSystemSafe
        }
        if (packageName in config.customAllowedPackages) {
            return true to strings.nightReasonManualAllowed
        }
        if (packageName in config.customBlockedPackages) {
            return false to strings.nightReasonManualBlocked
        }

        val appInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
        }.getOrNull()

        val label = appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }.orEmpty()
        val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        @Suppress("DEPRECATION")
        val isGame = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        val category = if (appInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appInfo.category else -1

        val browserPkgs = queryPackagesForIntent(
            pm,
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE)
        )
        val dialerPkgs = queryPackagesForIntent(pm, Intent(Intent.ACTION_DIAL))
        val smsPkgs = queryPackagesForIntent(
            pm,
            Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:12345"))
        )

        val (disposition, reason) = classifyRuleBased(
            packageName = packageName,
            appLabel = label,
            androidCategory = category,
            isGameFlag = isGame,
            isSystemApp = isSystem,
            isBrowserIntentHandler = packageName in browserPkgs,
            isDialerOrSmsHandler = packageName in dialerPkgs || packageName in smsPkgs,
            ownPackageName = context.packageName,
            launcherPackages = launcherPkgs,
            imePackages = imePkgs,
            strings = strings
        )
        return (disposition != AppNightDisposition.DISTRACTING_BLOCKED) to reason
    }

    private fun navigationPackages(pm: PackageManager): Set<String> =
        queryPackagesForIntent(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) +
            listOf(Settings.ACTION_SETTINGS, Settings.ACTION_ACCESSIBILITY_SETTINGS, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .flatMap { action ->
                    val intent = Intent(action).apply {
                        if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                            data = android.net.Uri.parse("package:android")
                        }
                    }
                    queryPackagesForIntent(pm, intent, systemOnly = true)
                }

    private var cachedQueryTime = 0L
    private val packageQueryCache = mutableMapOf<String, Set<String>>()

    private fun queryPackagesForIntent(pm: PackageManager, intent: Intent, systemOnly: Boolean = false): Set<String> {
        val now = System.currentTimeMillis()
        val key = "${systemOnly}_${intent.action}_${intent.categories?.sorted()?.joinToString(",")}_${intent.data}"
        synchronized(packageQueryCache) {
            if (now - cachedQueryTime < 30_000L) {
                packageQueryCache[key]?.let { return it }
            } else {
                packageQueryCache.clear()
                cachedQueryTime = now
            }
        }

        val result = runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            resolved.mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                val flags = info.applicationInfo.flags
                info.packageName.takeIf { !systemOnly || (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0 }
            }.toSet()
        }.getOrDefault(emptySet())

        synchronized(packageQueryCache) {
            packageQueryCache[key] = result
        }
        return result
    }
}
