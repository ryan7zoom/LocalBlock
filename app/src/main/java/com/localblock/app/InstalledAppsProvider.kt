package com.localblock.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

@Immutable
data class LaunchableApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap
)

object InstalledAppsProvider {

    private const val ICON_SIZE_PX = 96

    @Volatile
    private var cachedApps: List<LaunchableApp>? = null

    /**
     * Loads and caches user-launchable apps with pre-rasterized icons.
     * Always call this off the main thread (e.g., Dispatchers.IO).
     */
    fun loadLaunchableApps(context: Context, forceRefresh: Boolean = false): List<LaunchableApp> {
        if (!forceRefresh) {
            cachedApps?.let { return it }
        }

        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(intent, 0)
        val ownPackage = context.packageName

        val loaded = resolveInfos
            .asSequence()
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == ownPackage) return@mapNotNull null
                val label = info.loadLabel(pm).toString().ifBlank { pkg }
                val drawable = info.loadIcon(pm)
                LaunchableApp(
                    label = label,
                    packageName = pkg,
                    icon = drawableToBitmap(drawable, ICON_SIZE_PX).asImageBitmap()
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()

        cachedApps = loaded
        return loaded
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }
}
