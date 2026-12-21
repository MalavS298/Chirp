package com.example.chirp.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/**
 * Bridges Chrome web domains (synced via Supabase `groups.sites`) and Android package names
 * so changing limits on either Chrome or Android seamlessly protects both devices.
 */
object DomainAppMapper {
    private val domainToPackages: Map<String, List<String>> = mapOf(
        "youtube.com" to listOf("com.google.android.youtube", "app.revanced.android.youtube"),
        "instagram.com" to listOf("com.instagram.android"),
        "tiktok.com" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "reddit.com" to listOf("com.reddit.frontpage"),
        "x.com" to listOf("com.twitter.android"),
        "twitter.com" to listOf("com.twitter.android"),
        "facebook.com" to listOf("com.facebook.katana", "com.facebook.lite"),
        "snapchat.com" to listOf("com.snapchat.android"),
        "netflix.com" to listOf("com.netflix.mediaclient"),
        "twitch.tv" to listOf("tv.twitch.android.app"),
        "discord.com" to listOf("com.discord"),
        "pinterest.com" to listOf("com.pinterest"),
        "threads.net" to listOf("com.instagram.barcelona"),
        "linkedin.com" to listOf("com.linkedin.android"),
        "hulu.com" to listOf("com.hulu.plus"),
        "primevideo.com" to listOf("com.amazon.avod.thirdpartyclient"),
        "disneyplus.com" to listOf("com.disney.disneyplus"),
        "max.com" to listOf("com.wbd.stream"),
        "spotify.com" to listOf("com.spotify.music"),
        "tumblr.com" to listOf("com.tumblr"),
        "9gag.com" to listOf("com.ninegag.android.app"),
        "bereal.com" to listOf("com.bereal.ft"),
        "webtoon.com" to listOf("com.naver.linewebtoon"),
        "roblox.com" to listOf("com.roblox.client")
    )

    private val packageToDomain: Map<String, String> = buildMap {
        domainToPackages.forEach { (domain, pkgs) ->
            pkgs.forEach { pkg ->
                if (!containsKey(pkg)) put(pkg, domain)
            }
        }
    }

    fun domainForPackage(packageName: String): String? = packageToDomain[packageName]

    fun packagesForDomain(domain: String): List<String> {
        val clean = ChirpHelpers.normalizeDomain(domain)
        return domainToPackages[clean] ?: emptyList()
    }

    /**
     * Checks whether an Android app package belongs to the given LimitGroup,
     * either via explicit Android selection or via its mapped Chrome domain.
     */
    fun isPackageInGroup(packageName: String, group: LimitGroup): Boolean {
        if (packageName in group.androidPackages) return true
        val mapped = packageToDomain[packageName] ?: return false
        return group.sites.any { ChirpHelpers.siteMatch(mapped, it) }
    }

    /**
     * Key used inside `usage_daily.hosts` so Chrome domains match directly when known,
     * and Android package names are preserved cleanly otherwise.
     */
    fun usageKeyForPackage(packageName: String): String =
        packageToDomain[packageName] ?: packageName

    fun isNeverBlockPackage(context: Context, packageName: String): Boolean {
        if (packageName == context.packageName) return true
        if (packageName in setOf(
                "com.android.systemui",
                "com.android.settings",
                "com.android.phone",
                "com.android.server.telecom",
                "com.google.android.dialer",
                "com.android.dialer",
                "com.samsung.android.dialer",
                "com.android.emergency",
                "com.google.android.apps.safetyhub",
                "com.android.inputmethod.latin",
                "com.google.android.inputmethod.latin",
                "com.samsung.android.honeyboard",
                "com.android.permissioncontroller",
                "com.google.android.permissioncontroller",
                "com.android.packageinstaller",
                "com.google.android.packageinstaller"
            )
        ) return true

        // Never block the active home launcher
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeResolve = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return homeResolve?.activityInfo?.packageName == packageName
    }

    fun getInstalledLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolves
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { !isNeverBlockPackage(context, it) }
            .map { pkg ->
                val label = try {
                    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, 0)
                    }
                    pm.getApplicationLabel(info).toString()
                } catch (_: Exception) {
                    pkg
                }
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    mappedDomain = domainForPackage(pkg)
                )
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.mappedDomain != null }
                    .thenBy { it.label.lowercase() }
            )
    }

    fun appLabelForPackage(context: Context, packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            domainForPackage(packageName) ?: packageName.substringAfterLast('.')
        }
    }
}
