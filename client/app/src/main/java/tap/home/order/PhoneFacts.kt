package tap.home.order

import android.os.Build
import android.util.DisplayMetrics
import org.json.JSONObject

/** Facts the order sends with every description. The person does not type them. */
object PhoneFacts {
    fun json(metrics: DisplayMetrics): JSONObject {
        val cssWidth = (metrics.widthPixels / metrics.density).toInt()
        val cssHeight = (metrics.heightPixels / metrics.density).toInt()
        return JSONObject()
            .put("manufacturer", Build.MANUFACTURER)
            .put("model", Build.MODEL)
            .put("release", Build.VERSION.RELEASE)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("width", metrics.widthPixels)
            .put("height", metrics.heightPixels)
            .put("density", metrics.densityDpi)
            // CSS pixels are what a page's width and font-size mean.
            .put("cssWidth", cssWidth)
            .put("cssHeight", cssHeight)
    }
}
