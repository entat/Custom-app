package com.example.custom.features.night

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.inputmethod.InputMethodManager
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

/**
 * Smart on-device classifier that inspects installed apps using Android's ApplicationInfo categories,
 * system intents (Dialer, Launcher, IME, Browser, SMS), and semantic package/name heuristics.
 */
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

    /**
     * Pure-logic classification function suitable for both runtime inspection and JVM unit testing.
     */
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
        imePackages: Set<String> = emptySet()
    ): Pair<AppNightDisposition, String> {
        if (isAlwaysSystemSafe(packageName, ownPackageName, launcherPackages, imePackages)) {
            return AppNightDisposition.ALWAYS_SYSTEM_SAFE to "רכיב מערכת חיוני"
        }

        if (isDialerOrSmsHandler) {
            return AppNightDisposition.ESSENTIAL_ALLOWED to "שיחות / הודעות SMS חיוניות"
        }

        if (isBrowserIntentHandler) {
            return AppNightDisposition.DISTRACTING_BLOCKED to "זוהה: דפדפן אינטרנט"
        }

        if (isGameFlag || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && androidCategory == ApplicationInfo.CATEGORY_GAME)) {
            return AppNightDisposition.DISTRACTING_BLOCKED to "זוהה: משחק"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (androidCategory) {
                ApplicationInfo.CATEGORY_SOCIAL ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to "זוהה: רשת חברתית"
                ApplicationInfo.CATEGORY_VIDEO ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to "זוהה: וידאו וסטרימינג"
                ApplicationInfo.CATEGORY_NEWS ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to "זוהה: חדשות ותוכן"
                ApplicationInfo.CATEGORY_AUDIO ->
                    return AppNightDisposition.DISTRACTING_BLOCKED to "זוהה: מוזיקה ואודיו"
                ApplicationInfo.CATEGORY_MAPS ->
                    return AppNightDisposition.ESSENTIAL_ALLOWED to "זוהה: ניווט ומפות"
            }
        }

        val combined = "${packageName.lowercase(Locale.ROOT)} ${appLabel.lowercase(Locale.ROOT)}"

        if (distractingKeywords.any { combined.contains(it) }) {
            val reason = when {
                combined.contains("facebook") || combined.contains("instagram") || combined.contains("tiktok") ||
                    combined.contains("twitter") || combined.contains("reddit") -> "זוהה: רשת חברתית"
                combined.contains("youtube") || combined.contains("netflix") || combined.contains("spotify") ->
                    "זוהה: מדיה וסטרימינג"
                combined.contains("chrome") || combined.contains("browser") || combined.contains("firefox") ->
                    "זוהה: דפדפן"
                combined.contains("whatsapp") || combined.contains("telegram") || combined.contains("discord") ||
                    combined.contains("orca") -> "זוהה: צ׳אט שעלול להסיח דעת"
                else -> "זוהה: אפליקציה מסיחת דעת"
            }
            return AppNightDisposition.DISTRACTING_BLOCKED to reason
        }

        if (essentialKeywords.any { combined.contains(it) }) {
            return AppNightDisposition.ESSENTIAL_ALLOWED to "זוהה: אפליקציה נחוצה"
        }

        return if (isSystemApp) {
            AppNightDisposition.ESSENTIAL_ALLOWED to "שירות מערכת"
        } else {
            AppNightDisposition.DISTRACTING_BLOCKED to "סווג כלא-חיוני לשעות הלילה"
        }
    }

    fun scanInstalledApps(
        context: Context,
        config: NightModeConfig
    ): List<ClassifiedApp> {
        val pm = context.packageManager
        val launcherPkgs = queryPackagesForIntent(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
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
                    imePackages = imePkgs
                )

                val isLockedSafe = disposition == AppNightDisposition.ALWAYS_SYSTEM_SAFE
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
        val pm = context.packageManager
        val launcherPkgs = queryPackagesForIntent(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        val imePkgs = runCatching {
            context.getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList?.map { it.packageName }?.toSet().orEmpty()
        }.getOrDefault(emptySet())

        if (isAlwaysSystemSafe(packageName, context.packageName, launcherPkgs, imePkgs)) {
            return true to "רכיב מערכת חיוני"
        }
        if (packageName in config.customAllowedPackages) {
            return true to "אושר ידנית על ידך"
        }
        if (packageName in config.customBlockedPackages) {
            return false to "נחסם ידנית לשעות הלילה"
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
            imePackages = imePkgs
        )
        return (disposition != AppNightDisposition.DISTRACTING_BLOCKED) to reason
    }

    private fun queryPackagesForIntent(pm: PackageManager, intent: Intent): Set<String> {
        return runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
        }.getOrDefault(emptySet())
    }
}
