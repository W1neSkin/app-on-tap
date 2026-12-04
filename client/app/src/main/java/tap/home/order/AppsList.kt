package tap.home.order

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import kotlin.concurrent.thread

/**
 * The apps the computer has built.
 * List is a compact row on a separate plate.
 * Cards put a larger piece of the first screen on top, with a gap between plates.
 * A grey row is not on the phone. The arrow installs it again.
 */
object AppsList {

    fun show(
        parent: LinearLayout,
        activity: Activity,
        apps: JSONArray,
        cards: Boolean,
        onOpen: (android.content.Intent) -> Unit,
        onInstall: (String) -> Unit,
        onContinue: (String, String) -> Unit,
        onDelete: (String) -> Unit,
        onShare: (String, String) -> Unit
    ) {
        parent.removeAllViews()
        val density = activity.resources.displayMetrics.density
        for (i in 0 until apps.length()) {
            val app = apps.getJSONObject(i)
            val slug = app.optString("slug")
            val label = app.optString("label")
            val whenText = timeText(app.optLong("modified", 0L))
            val launch = activity.packageManager.getLaunchIntentForPackage("tap.home.$slug")
            val onPhone = launch != null
            val ink = if (onPhone) 0xFFF2F2F2.toInt() else 0xFF9AA0A6.toInt()
            // List uses a small piece. Cards use a wider piece of the top, not the whole page.
            val gap = (16 * density).toInt()
            val pad = (12 * density).toInt()
            val previewWidth = if (cards) {
                activity.resources.displayMetrics.widthPixels - gap * 2 - pad * 2
            } else {
                (120 * density).toInt()
            }
            val previewHeight = ((if (cards) 210 else 96) * density).toInt()
            // Lay the page out at phone width, then shrink it. Otherwise the text is huge.
            val fullW = (411 * density).toInt()
            val fullH = (720 * density).toInt()
            val scale = previewWidth / fullW.toFloat()
            val preview = FrameLayout(activity)
            preview.clipChildren = true
            preview.layoutParams = LinearLayout.LayoutParams(previewWidth, previewHeight)
            val letter = TextView(activity)
            letter.text = if (label.isEmpty()) "?" else label.substring(0, 1).uppercase()
            letter.gravity = Gravity.CENTER
            letter.setTextColor(ink)
            letter.textSize = 18f
            letter.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            val thumb = PageThumb(activity)
            thumb.layoutParams = FrameLayout.LayoutParams(fullW, fullH)
            thumb.pivotX = 0f
            thumb.pivotY = 0f
            thumb.scaleX = scale
            thumb.scaleY = scale
            preview.addView(letter)
            preview.addView(thumb)
            thread {
                val html = try {
                    OrderClient.get("/apps/$slug/page")
                } catch (_: Exception) {
                    null
                }
                activity.runOnUiThread {
                    if (activity.isFinishing || html.isNullOrBlank()) return@runOnUiThread
                    thumb.show(html)
                }
            }

            val name = TextView(activity)
            name.text = label
            name.setTextColor(ink)
            name.textSize = if (cards) 18f else 16f
            name.maxLines = 2
            val column = LinearLayout(activity)
            column.orientation = LinearLayout.VERTICAL
            val columnParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            columnParams.marginStart = (12 * density).toInt()
            column.layoutParams = columnParams
            column.addView(name)
            if (whenText.isNotEmpty()) {
                val time = TextView(activity)
                time.text = whenText
                time.setTextColor(0xFF9AA0A6.toInt())
                time.textSize = 13f
                column.addView(time)
            }
            if (!onPhone) {
                val note = TextView(activity)
                note.text = "Not on this phone"
                note.setTextColor(ink)
                note.textSize = 14f
                column.addView(note)
            }

            val actions = LinearLayout(activity)
            actions.orientation = LinearLayout.HORIZONTAL
            actions.gravity = Gravity.CENTER_VERTICAL
            actions.addView(smallButton(activity, R.drawable.ic_share, "Share") {
                onShare(slug, label)
            })
            actions.addView(smallButton(activity, R.drawable.ic_more, "Continue") {
                onContinue(slug, label)
            })
            actions.addView(smallButton(activity, 0, "Remove") {
                AlertDialog.Builder(activity)
                    .setMessage("Remove $label from the computer?")
                    .setPositiveButton("Remove") { _, _ -> onDelete(slug) }
                    .setNegativeButton("Cancel", null)
                    .show()
            })
            if (!onPhone) {
                actions.addView(smallButton(activity, R.drawable.ic_check, "Install") {
                    onInstall(slug)
                })
            }

            val plate = LinearLayout(activity)
            plate.gravity = Gravity.CENTER_VERTICAL
            val plateParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            plateParams.setMargins(gap, 0, gap, gap)
            plate.layoutParams = plateParams
            plate.setPadding(pad, pad, pad, pad)
            plate.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF1C1E22.toInt())
                cornerRadius = 16f * density
            }
            if (cards) {
                // Picture on top, words under it. The gap above keeps the next plate apart.
                plate.orientation = LinearLayout.VERTICAL
                columnParams.marginStart = 0
                column.layoutParams = columnParams
                val under = LinearLayout(activity)
                under.orientation = LinearLayout.HORIZONTAL
                under.gravity = Gravity.CENTER_VERTICAL
                under.setPadding(0, (10 * density).toInt(), 0, 0)
                under.addView(column)
                under.addView(actions)
                plate.addView(preview)
                plate.addView(under)
            } else {
                plate.orientation = LinearLayout.HORIZONTAL
                plate.addView(preview)
                plate.addView(column)
                plate.addView(actions)
            }
            // The preview used to swallow the tap, so the row never opened the app.
            if (onPhone && launch != null) {
                val open = { onOpen(launch) }
                plate.setOnClickListener { open() }
                preview.setOnClickListener { open() }
                thumb.setOnTouchListener { _, event ->
                    if (event.action == android.view.MotionEvent.ACTION_UP) open()
                    true
                }
            }
            parent.addView(plate)
        }
    }

    private fun timeText(millis: Long): String {
        if (millis <= 0L) return ""
        val format = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.US)
        return format.format(java.util.Date(millis))
    }

    private fun smallButton(activity: Activity, icon: Int, description: String, action: () -> Unit): View {
        val density = activity.resources.displayMetrics.density
        val size = (40 * density).toInt()
        val view: View = if (icon == 0) {
            TextView(activity).apply {
                text = "×"
                gravity = Gravity.CENTER
                setTextColor(0xFFF2F2F2.toInt())
                textSize = 20f
            }
        } else {
            ImageView(activity).apply {
                setImageResource(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val pad = (8 * density).toInt()
                setPadding(pad, pad, pad, pad)
            }
        }
        view.layoutParams = LinearLayout.LayoutParams(size, size)
        view.contentDescription = description
        view.setOnClickListener { action() }
        return view
    }
}

/** The first screen of an app, scaled into the list. Touches pass to the row. */
private class PageThumb(context: android.content.Context) : WebView(context) {
    init {
        setBackgroundColor(0xFF121316.toInt())
        settings.javaScriptEnabled = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        setOnTouchListener { _, _ -> true }
    }

    fun show(html: String) {
        val stub = "<script>window.Tap=window.Tap||{load:function(){return '';},save:function(){},photos:function(){return '[]';},photo:function(){return '';},share:function(){},copy:function(){}};</script>"
        val page = if (html.contains("<head>", ignoreCase = true)) {
            val at = html.indexOf("<head>", ignoreCase = true) + "<head>".length
            html.substring(0, at) + stub + html.substring(at)
        } else {
            stub + html
        }
        loadDataWithBaseURL("https://appassets.androidplatform.net/", page, "text/html", "utf-8", null)
    }
}
