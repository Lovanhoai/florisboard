package dev.patrickgold.florisboard.ime.clipboard

import android.content.ClipData
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore

object ScreenshotWatcher {
    @Volatile
    private var started = false
    private var lastId = -1L

    fun start(context: Context) {
        if (started) return
        started = true
        val appCtx = context.applicationContext
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                checkRecentScreenshot(appCtx)
            }
        }
        try {
            appCtx.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                obs,
            )
        } catch (_: Throwable) {
            started = false
        }
    }

    @Suppress("DEPRECATION")
    private fun checkRecentScreenshot(context: Context) {
        try {
            val proj = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.RELATIVE_PATH,
                    MediaStore.Images.Media.DISPLAY_NAME,
                )
            } else {
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.DATA,
                    MediaStore.Images.Media.DISPLAY_NAME,
                )
            }
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                proj,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { c ->
                if (!c.moveToFirst()) return
                val id = c.getLong(c.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
                if (id == lastId) return
                val added = c.getLong(c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED))
                if ((System.currentTimeMillis() / 1000L) - added > 15L) return
                val name = c.getString(c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)) ?: ""
                val rel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val idx = c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                    if (idx >= 0) c.getString(idx) ?: "" else ""
                } else {
                    val idx = c.getColumnIndex(MediaStore.Images.Media.DATA)
                    if (idx >= 0) c.getString(idx) ?: "" else ""
                }
                val match = rel.contains("screenshot", ignoreCase = true) ||
                    name.contains("screenshot", ignoreCase = true) ||
                    name.startsWith("Screenshot", ignoreCase = true)
                if (!match) return
                lastId = id
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Screenshot", uri))
            }
        } catch (_: Throwable) {
        }
    }
}
