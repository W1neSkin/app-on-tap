package tap.home.shell

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The one document the page is allowed to touch.
 *
 * The page calls [load] and [save]. It does not choose the file name.
 * [versionCode] is the installed app version. The document has its own
 * "version" field, and this class does not read it.
 *
 * The first start of a new versionCode copies the old file aside, once.
 * A bad update can then be rebuilt from the previous page.
 */
class Store(private val dir: File, private val versionCode: Int) {

    private val file = File(dir, "store.json")
    private val seen = File(dir, "seen-version.txt")

    @Synchronized
    fun noteThisVersion() {
        val previous = if (seen.exists()) seen.readText().trim().toIntOrNull() else null
        if (previous != null && previous != versionCode && file.exists()) {
            val aside = File(dir, "store-v$previous.json")
            if (!aside.exists()) {
                file.copyTo(aside)
            }
        }
        seen.writeText(versionCode.toString())
    }

    @Synchronized
    fun load(): String {
        if (!file.exists()) {
            // An empty document. The page decides what the fields mean.
            return """{"version":1}"""
        }
        return file.readText(Charsets.UTF_8)
    }

    @Synchronized
    fun save(json: String) {
        if (json.length > MAX_CHARS) {
            throw IllegalArgumentException("document is too large")
        }
        // One JSON document. The page may store an object or a list.
        // A string or broken text does not get stored.
        val body = json.trim()
        if (body.startsWith("[")) JSONArray(body) else JSONObject(body)
        val tmp = File(dir, "store.json.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("could not replace the stored document")
        }
        if (!tmp.renameTo(file)) {
            throw IllegalStateException("could not replace the stored document")
        }
    }

    private companion object {
        const val MAX_CHARS = 1_000_000
    }
}

/**
 * The only bridge into the shell.
 * The page calls Tap.load and Tap.save. Some pages also pass a name
 * before the document. Extra names are ignored. There is still one file.
 */
class StoreBridge(private val store: Store) {

    @android.webkit.JavascriptInterface
    fun load(): String = store.load()

    @android.webkit.JavascriptInterface
    fun load(name: String): String = store.load()

    @android.webkit.JavascriptInterface
    fun save(json: String) {
        store.save(json)
    }

    @android.webkit.JavascriptInterface
    fun save(name: String, json: String) {
        store.save(json)
    }
}
