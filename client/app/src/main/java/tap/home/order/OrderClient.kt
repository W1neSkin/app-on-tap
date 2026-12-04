package tap.home.order

import java.net.HttpURLConnection
import java.net.URL

/** Talks only to the home PC. The token never goes to the model. */
object OrderClient {
    private fun url(path: String): URL {
        return URL("http://${BuildConfig.PC_HOST}:${BuildConfig.PC_PORT}$path")
    }

    fun get(path: String): String = call("GET", path, null)

    fun post(path: String, json: String): String = call("POST", path, json)

    private fun call(method: String, path: String, json: String?): String {
        val connection = url(path).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 8000
        connection.readTimeout = 20000
        connection.setRequestProperty("Authorization", "Bearer ${BuildConfig.ORDER_TOKEN}")
        if (json != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (connection.responseCode !in 200..299) {
            throw IllegalStateException(if (text.isBlank()) "error ${connection.responseCode}" else text)
        }
        return text
    }

    fun download(path: String, dest: java.io.File) {
        val connection = url(path).openConnection() as HttpURLConnection
        connection.setRequestProperty("Authorization", "Bearer ${BuildConfig.ORDER_TOKEN}")
        connection.connectTimeout = 8000
        connection.readTimeout = 60000
        connection.inputStream.use { input -> dest.outputStream().use { input.copyTo(it) } }
    }
}
