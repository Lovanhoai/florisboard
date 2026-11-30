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
    private var isStarted = false
    private var lastHandledId: Long = -1L
    private var observer: ContentObserver? = null

    fun start(context: Context) {
        if (isStarted) return
        isStarted = true
        val appContext = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        val contentObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                checkLatestScreenshot(appContext)
            }
        }
        observer = contentObserver
        try {
            appContext.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver,
            )
        } catch (_: Throwable) {
            isStarted = false
        }
    }

    @Suppress("DEPRECATION")
    private fun checkLatestScreenshot(context: Context) {
        try {
            val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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

            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)

                val id = cursor.getLong(idCol)
                if (id == lastHandledId) return

                val dateAddedSec = cursor.getLong(dateCol)
                val nowSec = System.currentTimeMillis() / 1000L
                if (nowSec - dateAddedSec > 15L) return

                val displayName = cursor.getString(nameCol) ?: ""
                val pathStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val relCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                    if (relCol >= 0) cursor.getString(relCol) ?: "" else ""
                } else {
                    val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                    if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                }

                val isScreenshot = pathStr.contains("screenshot", ignoreCase = true) ||
                    displayName.contains("screenshot", ignoreCase = true) ||
                    displayName.startsWith("Screenshot", ignoreCase = true)

                if (!isScreenshot) return

                lastHandledId = id
                val imageUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    id,
                )
                val systemCm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                if (systemCm != null) {
                    val clip = ClipData.newUri(context.contentResolver, "Screenshot", imageUri)
                    systemCm.setPrimaryClip(clip)
                }
            }
        } catch (_: Throwable) {
            // Bo qua neu chua duoc cap quyen doc anh
        }
    }
}
