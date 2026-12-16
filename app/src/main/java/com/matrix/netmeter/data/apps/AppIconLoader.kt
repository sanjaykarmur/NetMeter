package com.matrix.netmeter.data.apps

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Loads app icons off the main thread with a small memory cache.
 *
 * Icons of apps NetMeter has saved history for are also kept as small PNGs in the app's private
 * storage, so an app that is later uninstalled can still be shown with its own icon.
 */
class AppIconLoader(context: Context) {

    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager
    private val iconDir = File(appContext.filesDir, "app_icons")
    private val memory = object : LruCache<String, ImageBitmap>(MEMORY_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val missing = HashSet<String>()

    suspend fun load(identity: AppIdentity, sizePx: Int): ImageBitmap? {
        val cacheKey = "${identity.key}@$sizePx"
        memory.get(cacheKey)?.let { return it }
        if (synchronized(missing) { cacheKey in missing }) return null
        val bitmap = withContext(Dispatchers.IO) {
            identity.iconPackage?.let { loadFromPackage(it, sizePx) } ?: loadFromDisk(identity.key)
        }
        if (bitmap == null) {
            synchronized(missing) { missing += cacheKey }
            return null
        }
        return bitmap.asImageBitmap().also { memory.put(cacheKey, it) }
    }

    /** Saves icons of installed apps that have no saved copy yet. Runs on the caller's dispatcher. */
    fun saveIcons(identities: List<AppIdentity>) {
        if (!iconDir.exists() && !iconDir.mkdirs()) return
        for (identity in identities) {
            val packageName = identity.iconPackage ?: continue
            if (identity.status != InstallStatus.INSTALLED) continue
            val file = fileFor(identity.key)
            if (file.exists()) continue
            val bitmap = loadFromPackage(packageName, SAVED_ICON_PX) ?: continue
            runCatching {
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.onFailure { file.delete() }
        }
    }

    fun deleteSavedIcons() {
        iconDir.listFiles()?.forEach { it.delete() }
        memory.evictAll()
        synchronized(missing) { missing.clear() }
    }

    private fun loadFromPackage(packageName: String, sizePx: Int): Bitmap? = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
        }
        info.loadIcon(pm)?.toBitmap(sizePx)
    }.getOrNull()

    private fun loadFromDisk(key: String): Bitmap? {
        val file = fileFor(key)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return File(iconDir, digest.joinToString("") { "%02x".format(it) } + ".png")
    }

    private fun Drawable.toBitmap(sizePx: Int): Bitmap {
        if (this is BitmapDrawable && bitmap != null && bitmap.width == sizePx && bitmap.height == sizePx) return bitmap
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, sizePx, sizePx)
        draw(canvas)
        return bitmap
    }

    companion object {
        private const val MEMORY_CACHE_BYTES = 8 * 1024 * 1024
        private const val SAVED_ICON_PX = 96
    }
}
