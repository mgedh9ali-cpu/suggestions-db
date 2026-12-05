package com.example.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isLikelyVpn: Boolean,
    val icon: ImageBitmap?
)

class InstalledAppsProvider(private val context: Context) {
    private val vpnKeywords = listOf(
        "vpn", "wireguard", "openvpn", "outline", "proton", "mullvad",
        "windscribe", "psiphon", "cloudflare", "onedotonedotonedotone",
        "warp", "surfshark", "nordvpn", "expressvpn", "adguard", "v2ray",
        "shadowsocks", "nekobox", "singbox", "clash", "tailscale", "orbot"
    )

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seenPackages = HashSet<String>()
        val results = mutableListOf<InstalledAppInfo>()

        for (resolveInfo in resolved) {
            val pkg = resolveInfo.activityInfo?.packageName ?: continue
            if (pkg == selfPkg || !seenPackages.add(pkg)) continue
            val label = resolveInfo.loadLabel(pm)?.toString()?.trim().orEmpty()
                .ifEmpty { pkg }
            val lowerPkg = pkg.lowercase()
            val lowerLabel = label.lowercase()
            val isVpn = vpnKeywords.any { lowerPkg.contains(it) || lowerLabel.contains(it) }
            val bitmap = runCatching {
                drawableToImageBitmap(resolveInfo.loadIcon(pm))
            }.getOrNull()

            results.add(
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isLikelyVpn = isVpn,
                    icon = bitmap
                )
            )
        }

        // Also check installed applications in case a VPN client lacks standard launcher metadata
        val allApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        for (appInfo in allApps) {
            val pkg = appInfo.packageName
            if (pkg == selfPkg || !seenPackages.add(pkg)) continue
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val lowerPkg = pkg.lowercase()
            val isVpn = vpnKeywords.any { lowerPkg.contains(it) }
            if (isSystem && !isVpn && pkg != "com.android.vending") continue
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent == null && !isVpn && pkg != "com.android.vending") continue

            val label = pm.getApplicationLabel(appInfo).toString().trim().ifEmpty { pkg }
            val bitmap = runCatching {
                drawableToImageBitmap(pm.getApplicationIcon(appInfo))
            }.getOrNull()

            results.add(
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isLikelyVpn = isVpn,
                    icon = bitmap
                )
            )
        }

        results.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isLikelyVpn }
                .thenBy { it.label.lowercase() }
        )
    }

    fun getAppLabel(packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    private fun drawableToImageBitmap(drawable: Drawable): ImageBitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, 96, 96, true).asImageBitmap()
        }
        val width = drawable.intrinsicWidth.coerceIn(48, 96)
        val height = drawable.intrinsicHeight.coerceIn(48, 96)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }
}
