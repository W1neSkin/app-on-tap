package tap.home.order

import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.webkit.WebView
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * One design at a time, inside a phone frame.
 * A sideways drag slides this screen out and the next one in.
 * The heart marks the look that "More like this" and "Build" use.
 */
class DesignDeck(context: Context) : LinearLayout(context) {

    var onIndex: (Int) -> Unit = {}
    private val pages = ArrayList<String>()
    private val names = ArrayList<String>()
    private var index = 0
    private var marked = -1
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var incoming = -1

    private val title = TextView(context)
    private val appName = TextView(context)
    private val icon = TextView(context)
    private val nameField = EditText(context)
    private val chips = LinearLayout(context)
    private val nameScroll = HorizontalScrollView(context)
    private var colorIndex = 0
    private var colorPicked = false
    private val iconColors = intArrayOf(
        0xFF1976D2.toInt(), 0xFF388E3C.toInt(), 0xFFF57C00.toInt(),
        0xFF7B1FA2.toInt(), 0xFF00838F.toInt(), 0xFFC2185B.toInt()
    )
    private val count = TextView(context)
    private val heart = ImageView(context)
    private val phone = FrameLayout(context)
    private var front = screen()
    private var back = screen()

    init {
        orientation = VERTICAL
        val bar = LinearLayout(context)
        bar.orientation = HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(20, 12, 20, 8)
        title.setTextColor(0xFFF2F2F2.toInt())
        title.textSize = 18f
        title.typeface = android.graphics.Typeface.createFromAsset(context.assets, "fonts/slab.ttf")
        appName.setTextColor(0xFFD0D3D8.toInt())
        appName.textSize = 16f
        appName.typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
        val namesCol = LinearLayout(context)
        namesCol.orientation = HORIZONTAL
        namesCol.gravity = Gravity.CENTER_VERTICAL
        namesCol.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        appName.maxLines = 1
        appName.ellipsize = android.text.TextUtils.TruncateAt.END
        val appParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        appParams.marginStart = (10 * resources.displayMetrics.density).toInt()
        appName.layoutParams = appParams
        namesCol.addView(title)
        namesCol.addView(appName)
        count.setTextColor(0xFF9AA0A6.toInt())
        count.textSize = 14f
        count.setPadding(12, 0, 12, 0)
        val heartSize = (36 * resources.displayMetrics.density).toInt()
        heart.layoutParams = LayoutParams(heartSize, heartSize)
        heart.setImageResource(R.drawable.ic_heart)
        heart.scaleType = ImageView.ScaleType.FIT_CENTER
        heart.setOnClickListener { toggleMark() }
        bar.addView(namesCol)
        bar.addView(count)
        bar.addView(heart)
        addView(bar)
        addIdentity()

        val density = resources.displayMetrics.density
        val side = (28 * density).toInt()
        val phoneParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        phoneParams.setMargins(side, (8 * density).toInt(), side, (12 * density).toInt())
        phone.layoutParams = phoneParams
        phone.background = GradientDrawable().apply {
            setColor(0xFF1C1E22.toInt())
            cornerRadius = 40f * density
            setStroke((2 * density).toInt(), 0xFF3A3D44.toInt())
        }
        phone.setPadding((10 * density).toInt(), (28 * density).toInt(), (10 * density).toInt(), (12 * density).toInt())
        val pill = View(context)
        val pillParams = FrameLayout.LayoutParams(
            (64 * density).toInt(),
            (7 * density).toInt(),
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        )
        pillParams.topMargin = (10 * density).toInt()
        pill.layoutParams = pillParams
        pill.background = GradientDrawable().apply {
            setColor(0xFF0A0A0C.toInt())
            cornerRadius = 8f * density
        }
        phone.addView(back)
        phone.addView(front)
        phone.addView(pill)
        front.setOnTouchListener { _, event -> onSwipe(event) }
        addView(phone)
    }

    fun setAppName(name: String) {
        appName.text = name
        if (nameField.text.isNullOrBlank()) nameField.setText(name)
        paintIcon()
    }

    /** Other launcher names the model offered. Tap one to put it in the field. */
    fun setNames(list: List<String>) {
        if (nameField.text.isNullOrBlank()) nameField.setText(list.firstOrNull().orEmpty())
        chips.removeAllViews()
        nameScroll.visibility = if (list.size < 2) View.GONE else View.VISIBLE
        val density = resources.displayMetrics.density
        for (name in list) {
            val chip = TextView(context)
            chip.text = name
            chip.setTextColor(0xFFD0D3D8.toInt())
            chip.textSize = 14f
            val pad = (8 * density).toInt()
            chip.setPadding(pad, pad / 2, pad, pad / 2)
            chip.setOnClickListener { nameField.setText(name) }
            chips.addView(chip)
        }
        paintIcon()
    }

    fun chosenName(): String = nameField.text?.toString()?.trim().orEmpty()

    /** -1 until the person taps the icon. Then the build uses that color. */
    fun chosenColor(): Int = if (colorPicked) colorIndex else -1

    private fun addIdentity() {
        val density = resources.displayMetrics.density
        val row = LinearLayout(context)
        row.orientation = HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val side = (20 * density).toInt()
        row.setPadding(side, 0, side, (4 * density).toInt())
        val size = (40 * density).toInt()
        icon.layoutParams = LayoutParams(size, size)
        icon.gravity = Gravity.CENTER
        icon.setTextColor(0xFFFFFFFF.toInt())
        icon.textSize = 18f
        icon.setOnClickListener {
            colorPicked = true
            colorIndex = (colorIndex + 1) % iconColors.size
            paintIcon()
        }
        nameField.setTextColor(0xFFF2F2F2.toInt())
        nameField.setHintTextColor(0xFF9AA0A6.toInt())
        nameField.hint = "App name"
        nameField.textSize = 16f
        nameField.setBackgroundColor(0x00000000)
        nameField.isSingleLine = true
        val fieldParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        fieldParams.marginStart = (12 * density).toInt()
        nameField.layoutParams = fieldParams
        nameField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                appName.text = s
                paintIcon()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        row.addView(icon)
        row.addView(nameField)
        addView(row)
        chips.orientation = HORIZONTAL
        nameScroll.isHorizontalScrollBarEnabled = false
        nameScroll.addView(chips)
        val scrollParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        scrollParams.setMargins(side, 0, side, (4 * density).toInt())
        nameScroll.layoutParams = scrollParams
        nameScroll.visibility = View.GONE
        addView(nameScroll)
        paintIcon()
    }

    private fun paintIcon() {
        val name = chosenName()
        icon.text = if (name.isEmpty()) "?" else name.substring(0, 1).uppercase()
        icon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(iconColors[colorIndex])
        }
    }

    fun setPages(html: List<String>, labels: List<String>) {
        pages.clear()
        pages.addAll(html)
        names.clear()
        names.addAll(labels)
        marked = -1
        show(0)
    }

    /** The marked look, or the one on screen when nothing is marked. */
    fun choiceIndex(): Int = if (marked >= 0) marked else index

    private fun show(next: Int) {
        if (pages.isEmpty()) return
        index = next.coerceIn(0, pages.lastIndex)
        load(front, index)
        front.translationX = 0f
        back.translationX = widthOf()
        header()
        onIndex(index)
    }

    private fun onSwipe(event: MotionEvent): Boolean {
        val width = widthOf()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                dragging = false
                front.animate().cancel()
                back.animate().cancel()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!dragging && abs(dx) > 28 && abs(dx) > abs(dy)) {
                    val next = if (dx < 0) index + 1 else index - 1
                    if (next in pages.indices) {
                        dragging = true
                        incoming = next
                        load(back, next)
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                if (dragging) {
                    front.translationX = dx
                    back.translationX = dx + if (incoming > index) width else -width
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return false
                val dx = event.x - downX
                val commit = abs(dx) > width * 0.22f
                val fromRight = incoming > index
                front.animate().translationX(if (commit) if (fromRight) -width else width else 0f)
                    .setDuration(240).start()
                back.animate().translationX(if (commit) 0f else if (fromRight) width else -width)
                    .setDuration(240)
                    .withEndAction {
                        if (commit) settle()
                        dragging = false
                    }
                    .start()
                return true
            }
        }
        return dragging
    }

    /** The page that slid in becomes the one under the finger. */
    private fun settle() {
        val arrived = front
        front = back
        back = arrived
        index = incoming
        front.translationX = 0f
        back.translationX = widthOf()
        front.setOnTouchListener { _, event -> onSwipe(event) }
        back.setOnTouchListener(null)
        header()
        onIndex(index)
    }

    private fun load(view: WebView, at: Int) {
        view.loadDataWithBaseURL(
            "https://appassets.androidplatform.net/",
            withTap(pages[at]),
            "text/html",
            "utf-8",
            null
        )
    }

    private fun widthOf(): Float {
        val measured = phone.width - phone.paddingLeft - phone.paddingRight
        return if (measured > 0) measured.toFloat() else resources.displayMetrics.widthPixels.toFloat()
    }

    private fun header() {
        title.text = names.getOrElse(index) { "" }
        count.text = "${index + 1} / ${pages.size}"
        paintHeart()
    }

    private fun toggleMark() {
        marked = if (marked == index) -1 else index
        paintHeart()
    }

    private fun paintHeart() {
        val on = marked == index
        heart.setColorFilter(if (on) 0xFFFF5A7A.toInt() else 0xFF9AA0A6.toInt())
    }

    private fun screen(): WebView {
        val view = WebView(context)
        val density = resources.displayMetrics.density
        view.setBackgroundColor(0xFF121316.toInt())
        view.settings.javaScriptEnabled = true
        view.settings.useWideViewPort = true
        view.settings.loadWithOverviewMode = false
        view.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        val radius = 28f * density
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(target: View, outline: Outline) {
                outline.setRoundRect(0, 0, target.width, target.height, radius)
            }
        }
        view.clipToOutline = true
        return view
    }

    private fun withTap(page: String): String {
        val stub = "<script>window.Tap=window.Tap||{load:function(){return '';},save:function(){},photos:function(){return '[]';},photo:function(){return '';},share:function(){},copy:function(){}};</script>"
        val head = page.indexOf("<head>", ignoreCase = true)
        if (head < 0) return stub + page
        val at = head + "<head>".length
        return page.substring(0, at) + stub + page.substring(at)
    }
}
