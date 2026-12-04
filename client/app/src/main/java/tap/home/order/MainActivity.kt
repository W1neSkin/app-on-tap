package tap.home.order

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.webkit.WebView
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/**
 * Dark order app. Two views, switched from the bottom bar:
 * the apps already made, and a new description.
 * Designs appear only after a description is sent.
 * The description, microphone, and send button share one rounded bar.
 */
class MainActivity : Activity() {
    private lateinit var appsPage: View
    private lateinit var orderPage: View
    private lateinit var grid: LinearLayout
    private lateinit var designsScroll: View
    private lateinit var designs: LinearLayout
    private lateinit var spacer: View
    private lateinit var composer: View
    private lateinit var status: TextView
    private lateinit var input: TextView
    private var orderId: String? = null
    private var selected = 0
    @Volatile private var polling = false
    /**
     * True after Build or More, until the order leaves the old "choosing" state.
     * More never goes through "building", so a later "designing" also clears this.
     */
    @Volatile private var hold = false
    /** The next "choosing" after More is a new set of looks, even if it arrives at once. */
    @Volatile private var awaitingLooks = false
    private var downloadStarted = false
    /** Set while the person is about to revise an app that already exists. */
    private var revisingSlug: String? = null
    private var appsJson = JSONArray()
    private var cards = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        appsPage = findViewById(R.id.apps_page)
        orderPage = findViewById(R.id.order_page)
        grid = findViewById(R.id.apps_grid)
        designsScroll = findViewById(R.id.designs_scroll)
        designs = findViewById(R.id.designs)
        spacer = findViewById(R.id.order_spacer)
        composer = findViewById(R.id.composer)
        status = findViewById(R.id.status)
        input = findViewById(R.id.description)
        findViewById<View>(R.id.tab_apps).setOnClickListener { showApps() }
        findViewById<View>(R.id.tab_new).setOnClickListener {
            revisingSlug = null
            showOrder()
        }
        cards = getPreferences(MODE_PRIVATE).getBoolean("cards", false)
        val viewToggle = findViewById<TextView>(R.id.apps_view)
        viewToggle.text = if (cards) "List" else "Cards"
        viewToggle.setOnClickListener {
            cards = !cards
            getPreferences(MODE_PRIVATE).edit().putBoolean("cards", cards).apply()
            viewToggle.text = if (cards) "List" else "Cards"
            fillApps(appsJson)
        }
        findViewById<View>(R.id.mic).setOnClickListener { listen() }
        findViewById<ImageButton>(R.id.send).setOnClickListener { send() }
        if (!consumeInstall(intent)) showOrder()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeInstall(intent)
    }

    /** The system install dialog finished. Leave the building picture. */
    private fun consumeInstall(intent: Intent): Boolean {
        if (!intent.getBooleanExtra("installDone", false)) return false
        intent.removeExtra("installDone")
        clearOrderWait()
        if (intent.getBooleanExtra("installed", false)) {
            downloadStarted = false
            showApps()
        } else {
            status.visibility = View.VISIBLE
            status.text = "The install was not finished."
            composer.isEnabled = true
            showOrder()
        }
        return true
    }

    /** Drops the building picture and the look cards. */
    private fun clearOrderWait() {
        designs.removeAllViews()
        deck = null
        designsScroll.visibility = View.GONE
        spacer.visibility = View.VISIBLE
        hideChoiceButtons()
        status.visibility = View.GONE
        input.hint = "Describe it"
    }

    override fun onResume() {
        super.onResume()
        if (appsPage.visibility == View.VISIBLE) loadApps()
    }

    private fun showApps() {
        appsPage.visibility = View.VISIBLE
        orderPage.visibility = View.GONE
        markTab(true)
        loadApps()
    }

    private fun showOrder() {
        appsPage.visibility = View.GONE
        orderPage.visibility = View.VISIBLE
        markTab(false)
        // If a description was already answered, show those looks again.
        loadOpenOrder()
    }

    /** Blue marks the open page. */
    private fun markTab(apps: Boolean) {
        val blue = getColor(R.color.blue)
        val idle = getColor(R.color.text)
        tintTab(R.id.tab_apps_icon, R.id.tab_apps_label, if (apps) blue else idle)
        tintTab(R.id.tab_new_icon, R.id.tab_new_label, if (apps) idle else blue)
    }

    private fun tintTab(iconId: Int, labelId: Int, color: Int) {
        findViewById<ImageView>(iconId).imageTintList = ColorStateList.valueOf(color)
        findViewById<TextView>(labelId).setTextColor(color)
    }

    @Deprecated("Using the system speech screen.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 7 || resultCode != RESULT_OK) return
        val words = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) ?: return
        if (words.isEmpty()) return
        val current = input.text?.toString().orEmpty()
        input.text = if (current.isBlank()) words[0] else "$current ${words[0]}"
        showOrder()
    }

    private fun listen() {
        showOrder()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Describe it")
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 7)
        } catch (_: Exception) {
            status.text = "Voice is not available on this phone"
        }
    }

    private fun send() {
        val text = input.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        val revise = revisingSlug
        if (revise != null && (deck == null || designsScroll.visibility != View.VISIBLE)) {
            revisingSlug = null
            input.setText("")
            awaitingLooks = false
            showWaiting("Fixing the app", true)
            val body = JSONObject()
                .put("note", text)
                .put("phone", PhoneFacts.json(resources.displayMetrics))
            thread {
                try {
                    val response = JSONObject(OrderClient.post("/apps/$revise/continue", body.toString()))
                    orderId = response.getString("id")
                    runOnUiThread { poll() }
                } catch (error: Exception) {
                    runOnUiThread {
                        status.visibility = View.VISIBLE
                        val message = error.message ?: "Failed"
                        status.text = if (message.contains("busy")) "The computer is busy." else message
                        composer.isEnabled = true
                    }
                }
            }
            return
        }
        // While looks are on screen, the field is a change request, not a new order.
        if (deck != null && designsScroll.visibility == View.VISIBLE) {
            more()
            return
        }
        input.setText("")
        awaitingLooks = true
        showWaiting(waitCaption(false), false)
        val body = JSONObject()
            .put("description", text)
            .put("phone", PhoneFacts.json(resources.displayMetrics))
        thread {
            try {
                val response = JSONObject(OrderClient.post("/orders", body.toString()))
                orderId = response.getString("id")
                runOnUiThread { poll() }
            } catch (error: Exception) {
                runOnUiThread {
                    status.visibility = View.VISIBLE
                    status.text = error.message ?: "Cannot reach the computer"
                    composer.isEnabled = true
                }
            }
        }
    }

    private fun poll() {
        if (polling) return
        polling = true
        thread {
            val id = orderId ?: run {
                polling = false
                return@thread
            }
            try {
                repeat(150) {
                    try {
                        val json = JSONObject(OrderClient.get("/orders/$id"))
                        val state = json.optString("state")
                        // More is designing, then choosing. Build is building, then ready.
                        // A choosing read before that change is still the old set.
                        if (state == "designing" || state == "building" || state == "fixing") hold = false
                        val freshLooks = state == "choosing" && (!hold || awaitingLooks)
                        if (freshLooks) {
                            hold = false
                            awaitingLooks = false
                            val pages = json.getJSONArray("designs")
                            val label = json.optString("label")
                            runOnUiThread { showDesigns(pages, label, nameChoices(json)) }
                            return@thread
                        }
                        if (state == "ready") {
                            runOnUiThread { download(id) }
                            return@thread
                        }
                        if (state == "failed") {
                            hold = false
                            awaitingLooks = false
                            val text = failureText(json.optString("error"))
                            val pages = json.optJSONArray("designs")
                            val appLabel = json.optString("label")
                            runOnUiThread { showProblem(text, pages, appLabel) }
                            return@thread
                        }
                        if (state == "designing" || state == "building" || state == "fixing") {
                            val caption = when (state) {
                                "fixing" -> "Fixing the app"
                                "building" -> "Building the app"
                                else -> "Making three new looks"
                            }
                            runOnUiThread { setWaitCaption(caption, state != "designing") }
                        }
                    } catch (_: Exception) {
                    }
                    Thread.sleep(2000)
                }
            } finally {
                polling = false
            }
        }
    }

    /** The newest order that is waiting for a pick, if there is one. */
    private fun loadOpenOrder() {
        if (polling) return
        thread {
            try {
                val json = JSONObject(OrderClient.get("/orders/open"))
                val openState = json.optString("state")
                // A rebuild of this app must not drop the person back to an empty field
                // while the computer is still drawing or assembling.
                if (openState == "designing" || openState == "building" || openState == "fixing") {
                    orderId = json.optString("id")
                    val fixing = openState == "fixing"
                    val building = openState == "building" || fixing
                    awaitingLooks = openState == "designing"
                    val caption = if (fixing) "Fixing the app" else waitCaption(openState == "building")
                    runOnUiThread {
                        if (orderPage.visibility == View.VISIBLE) {
                            showWaiting(caption, building)
                            poll()
                        }
                    }
                    return@thread
                }
                if (openState == "failed") {
                    orderId = json.optString("id")
                    val text = failureText(json.optString("error"))
                    val pages = json.optJSONArray("designs")
                    val appLabel = json.optString("label")
                    runOnUiThread {
                        if (orderPage.visibility == View.VISIBLE) showProblem(text, pages, appLabel)
                    }
                    return@thread
                }
                if (openState == "choosing") {
                    orderId = json.optString("id")
                    val pages = json.getJSONArray("designs")
                    runOnUiThread {
                        if (orderPage.visibility == View.VISIBLE) {
                            showDesigns(pages, json.optString("label"), nameChoices(json))
                        }
                    }
                    return@thread
                }
                if (json.optString("state") == "ready") {
                    orderId = json.optString("id")
                    val slug = json.optString("slug")
                    val installed = try {
                        packageManager.getPackageInfo("tap.home.$slug", 0)
                        true
                    } catch (_: Exception) {
                        false
                    }
                    if (!installed && orderId != null) {
                        val id = orderId ?: return@thread
                        runOnUiThread { download(id) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private var deck: DesignDeck? = null

    /**
     * One look fills the screen. Swipe moves between them.
     * The heart marks the look used by More like this and Build.
     */
    private fun nameChoices(json: JSONObject): List<String> {
        val out = ArrayList<String>()
        val arr = json.optJSONArray("names")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val name = arr.optString(i).trim()
                if (name.isNotEmpty()) out.add(name)
            }
        }
        val label = json.optString("label").trim()
        if (out.isEmpty() && label.isNotEmpty()) out.add(label)
        return out
    }

    private fun showDesigns(items: JSONArray, label: String, launcherNames: List<String> = emptyList()) {
        polling = false
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
        composer.visibility = View.VISIBLE
        composer.isEnabled = true
        input.hint = "What should change?"
        status.visibility = View.GONE
        spacer.visibility = View.GONE
        designsScroll.visibility = View.VISIBLE
        designs.removeAllViews()
        designs.layoutParams.height = android.view.ViewGroup.LayoutParams.MATCH_PARENT
        val pages = ArrayList<String>()
        val names = ArrayList<String>()
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            pages.add(item.getString("page"))
            names.add(item.optString("name"))
        }
        val shown = DesignDeck(this)
        shown.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        )
        shown.setPages(pages, names)
        shown.setAppName(label)
        shown.setNames(if (launcherNames.isEmpty() && label.isNotBlank()) listOf(label) else launcherNames)
        shown.onIndex = { selected = shown.choiceIndex() }
        deck = shown
        selected = 0
        designs.addView(shown)
        showChoiceButtons()
    }

    private fun showChoiceButtons() {
        // Keep the actions on screen. Three tall pages used to push them out of reach.
        val order = findViewById<LinearLayout>(R.id.order_page)
        order.findViewWithTag<View>("choices")?.let { order.removeView(it) }
        val row = LinearLayout(this)
        row.tag = "choices"
        row.gravity = Gravity.CENTER
        row.setPadding(0, 4, 0, 0)
        val rowParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        rowParams.bottomMargin = (12 * resources.displayMetrics.density).toInt()
        row.layoutParams = rowParams
        row.addView(iconChoice(R.drawable.ic_more, "More like this") { more() })
        row.addView(iconChoice(R.drawable.ic_check, "Build") { choose() })
        order.addView(row, order.indexOfChild(composer))
    }

    private fun hideChoiceButtons() {
        val order = findViewById<LinearLayout>(R.id.order_page)
        order.findViewWithTag<View>("choices")?.let { order.removeView(it) }
    }

    /** Same-size round icon. The word stays only as a description for the phone. */
    private fun iconChoice(icon: Int, description: String, action: () -> Unit): ImageButton {
        val view = ImageButton(this)
        val size = (48 * resources.displayMetrics.density).toInt()
        val params = LinearLayout.LayoutParams(size, size)
        params.marginStart = (12 * resources.displayMetrics.density).toInt()
        params.marginEnd = params.marginStart
        view.layoutParams = params
        view.setImageResource(icon)
        view.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        val pad = (8 * resources.displayMetrics.density).toInt()
        view.setPadding(pad, pad, pad, pad)
        view.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(target: View, outline: android.graphics.Outline) {
                outline.setOval(0, 0, target.width, target.height)
            }
        }
        view.clipToOutline = true
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x00000000)
            setStroke((2 * resources.displayMetrics.density).toInt(), 0xFFF2F2F2.toInt())
        }
        view.contentDescription = description
        view.setOnClickListener { action() }
        return view
    }

    private fun choose() {
        val index = deck?.choiceIndex() ?: selected
        awaitingLooks = false
        showWaiting(waitCaption(true), true)
        postChoice(
            "/orders/$orderId/choose",
            JSONObject()
                .put("index", index)
                .put("name", deck?.chosenName().orEmpty())
                .put("color", deck?.chosenColor() ?: -1)
        )
    }

    private fun more() {
        // Read the look before showWaiting drops the deck.
        val note = input.text?.toString()?.trim().orEmpty()
        val index = deck?.choiceIndex() ?: selected
        input.setText("")
        awaitingLooks = true
        showWaiting(waitCaption(false), false)
        postChoice("/orders/$orderId/more", JSONObject().put("index", index).put("note", note))
    }

    /** A short sentence. "build failed" is not an explanation. */
    private fun failureText(raw: String): String {
        val reason = raw.trim()
        if (reason.equals("build failed", ignoreCase = true) || reason.isEmpty() || reason.length > 80) {
            return "The app was not built. The name was not accepted."
        }
        return reason
    }

    /**
     * The building picture stops. The looks come back, with one clear line
     * under them, so the person can try again.
     */
    private fun showProblem(text: String, pages: JSONArray?, appLabel: String) {
        if (pages != null && pages.length() > 0) {
            showDesigns(pages, appLabel)
        } else {
            designs.removeAllViews()
            deck = null
            designsScroll.visibility = View.GONE
            spacer.visibility = View.VISIBLE
            hideChoiceButtons()
        }
        composer.isEnabled = true
        status.visibility = View.VISIBLE
        status.text = text
    }

    /** Plain words for the wait. "Finding looks" did not say what is happening. */
    private fun waitCaption(building: Boolean): String {
        return if (building) "Building the app" else "Making three new looks"
    }

    /** The caption is painted on the phone picture, not in the small status line. */
    private fun setWaitCaption(caption: String, building: Boolean) {
        status.visibility = View.GONE
        for (i in 0 until designs.childCount) {
            val child = designs.getChildAt(i)
            if (child is WaitLook) {
                child.caption = caption
                child.building = building
            }
        }
    }

    /** The old looks leave the screen as soon as the button is tapped. */
    private fun showWaiting(label: String, building: Boolean) {
        hold = true
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
        // The words are drawn on the picture. The small line above the field stays hidden.
        status.visibility = View.GONE
        composer.isEnabled = false
        hideChoiceButtons()
        designs.removeAllViews()
        deck = null
        val wait = WaitLook(this)
        wait.caption = label
        wait.building = building
        wait.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        )
        designs.addView(wait)
        designs.layoutParams.height = android.view.ViewGroup.LayoutParams.MATCH_PARENT
        designsScroll.visibility = View.VISIBLE
        spacer.visibility = View.GONE
    }

    private fun postChoice(path: String, body: JSONObject) {
        thread {
            try {
                OrderClient.post(path, body.toString())
                // The previous poll, if any, must be allowed to end before this one starts.
                polling = false
                runOnUiThread { poll() }
            } catch (error: Exception) {
                hold = false
                awaitingLooks = false
                runOnUiThread {
                    composer.isEnabled = true
                    status.visibility = View.VISIBLE
                    status.text = error.message ?: "Failed"
                    // The computer still has the previous looks. Put them back.
                    loadOpenOrder()
                }
            }
        }
    }

    private fun download(id: String) {
        polling = false
        hold = false
        status.text = "Downloading"
        installFrom("/orders/$id/apk")
    }

    /** Fetches an APK the computer already has and opens the install dialog. */
    private fun installFrom(path: String) {
        if (downloadStarted) return
        downloadStarted = true
        thread {
            try {
                val file = File(cacheDir, "order.apk")
                OrderClient.download(path, file)
                runOnUiThread {
                    status.text = "Confirm install"
                    composer.isEnabled = true
                    Installer.start(this, file)
                }
            } catch (error: Exception) {
                downloadStarted = false
                runOnUiThread { status.text = error.message ?: "Download failed" }
            }
        }
    }

    /** Sends the APK through the system share sheet. The file comes from the computer. */
    private fun shareApp(slug: String, label: String) {
        thread {
            try {
                val safe = label.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { slug }
                val dir = File(cacheDir, "share").apply { mkdirs() }
                val file = File(dir, "$safe.apk")
                OrderClient.download("/apps/$slug/apk", file)
                runOnUiThread {
                    val uri = FileProvider.getUriForFile(this, "tap.home.order.files", file)
                    val send = Intent(Intent.ACTION_SEND)
                    send.type = "application/vnd.android.package-archive"
                    send.putExtra(Intent.EXTRA_STREAM, uri)
                    send.putExtra(Intent.EXTRA_SUBJECT, label)
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    send.clipData = ClipData.newRawUri(label, uri)
                    startActivity(Intent.createChooser(send, label))
                }
            } catch (error: Exception) {
                runOnUiThread {
                    android.widget.Toast.makeText(
                        this,
                        error.message ?: "Cannot reach the computer",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun beginContinue(slug: String, label: String) {
        revisingSlug = slug
        appsPage.visibility = View.GONE
        orderPage.visibility = View.VISIBLE
        markTab(false)
        clearOrderWait()
        input.hint = "What should change?"
        status.visibility = View.VISIBLE
        status.text = label
        composer.isEnabled = true
        showCurrentPage(slug)
    }

    /** The app as it is now, so the remark is written against the real screen. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun showCurrentPage(slug: String) {
        val web = WebView(this)
        web.setBackgroundColor(0xFF121316.toInt())
        web.settings.javaScriptEnabled = true
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = false
        web.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        )
        designs.layoutParams.height = android.view.ViewGroup.LayoutParams.MATCH_PARENT
        designs.addView(web)
        designsScroll.visibility = View.VISIBLE
        spacer.visibility = View.GONE
        thread {
            val html = try {
                OrderClient.get("/apps/$slug/page")
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                if (revisingSlug != slug) return@runOnUiThread
                if (html.isNullOrBlank()) {
                    status.text = "Cannot reach the computer"
                    return@runOnUiThread
                }
                val stub = "<script>window.Tap=window.Tap||{load:function(){return '';},save:function(){},photos:function(){return '[]';},photo:function(){return '';},share:function(){},copy:function(){}};</script>"
                val page = if (html.contains("<head>", ignoreCase = true)) {
                    val at = html.indexOf("<head>", ignoreCase = true) + "<head>".length
                    html.substring(0, at) + stub + html.substring(at)
                } else {
                    stub + html
                }
                web.loadDataWithBaseURL(
                    "https://appassets.androidplatform.net/",
                    page,
                    "text/html",
                    "utf-8",
                    null
                )
            }
        }
    }

    private fun loadApps() {
        thread {
            try {
                val apps = JSONArray(OrderClient.get("/apps"))
                runOnUiThread {
                    appsJson = apps
                    fillApps(apps)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    appsJson = JSONArray()
                    fillApps(appsJson)
                }
            }
        }
    }

    private fun fillApps(apps: JSONArray) {
        findViewById<TextView>(R.id.empty_apps).visibility = if (apps.length() == 0) View.VISIBLE else View.GONE
        AppsList.show(
            grid,
            this,
            apps,
            cards,
            onOpen = { startActivity(it) },
            onInstall = { installFrom("/apps/$it/apk") },
            onContinue = { slug, label -> beginContinue(slug, label) },
            onShare = { slug, label -> shareApp(slug, label) },
            onDelete = { slug ->
                thread {
                    try {
                        OrderClient.post("/apps/$slug/delete", "{}")
                        runOnUiThread { loadApps() }
                    } catch (error: Exception) {
                        runOnUiThread {
                            status.visibility = View.VISIBLE
                            status.text = error.message ?: "Failed"
                        }
                    }
                }
            }
        )
    }
}
