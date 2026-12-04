package tap.home.shell

import android.app.Activity
import android.content.ContentUris
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Size
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Reads pictures already on the phone. The page never gets a file path.
 * Tap.photos() is the list. Tap.photo(id) is one small JPEG.
 */
class Photos(private val activity: Activity) {

    fun granted(): Boolean {
        val images = android.Manifest.permission.READ_MEDIA_IMAGES
        val selected = android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        val old = android.Manifest.permission.READ_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT >= 33) {
            if (activity.checkSelfPermission(images) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return true
            }
            // Android 14 can allow only the pictures the person picked.
            return Build.VERSION.SDK_INT >= 34 &&
                activity.checkSelfPermission(selected) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        return activity.checkSelfPermission(old) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun listJson(): String {
        if (!granted()) return "[]"
        val list = JSONArray()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val cols = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
        val sort = MediaStore.Images.Media.DATE_ADDED + " DESC"
        activity.contentResolver.query(uri, cols, null, null, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            var count = 0
            while (cursor.moveToNext() && count < 80) {
                val item = JSONObject()
                item.put("id", cursor.getLong(idCol).toString())
                item.put("name", cursor.getString(nameCol) ?: "Photo")
                list.put(item)
                count++
            }
        }
        return list.toString()
    }

    fun thumb(id: String): String {
        if (!granted()) return ""
        val number = id.toLongOrNull() ?: return ""
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, number)
        val bitmap = try {
            if (Build.VERSION.SDK_INT >= 29) {
                activity.contentResolver.loadThumbnail(uri, Size(360, 360), null)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } ?: return ""
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, bytes)
        bitmap.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
    }
}
