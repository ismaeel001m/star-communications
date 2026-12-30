package com.starcommunications.app

import java.net.HttpURLConnection
import java.net.URL

/** Reads the small version file on the site and reports a newer test build. */
object UpdateChecker {
    const val VERSION_URL = "https://star-communications.vercel.app/downloads/android/latest.json"
    const val DOWNLOAD_PAGE_URL = "https://star-communications.vercel.app/download"

    private const val MAX_BYTES = 4096
    private val VERSION_CODE_REGEX = Regex("\"versionCode\"\\s*:\\s*(\\d{1,9})")
    private val VERSION_NAME_REGEX = Regex("\"version\"\\s*:\\s*\"([^\"]{1,32})\"")

    data class LatestBuild(val versionName: String, val versionCode: Int)

    fun parse(json: String): LatestBuild? {
        val code = VERSION_CODE_REGEX.find(json)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val name = VERSION_NAME_REGEX.find(json)?.groupValues?.get(1)?.trim().orEmpty()
        if (code < 1 || name.isEmpty()) return null
        return LatestBuild(name, code)
    }

    fun isNewer(latest: LatestBuild, currentVersionCode: Int): Boolean =
        latest.versionCode > currentVersionCode

    /** Returns null when the site cannot be reached or the file is invalid. */
    fun fetch(url: String = VERSION_URL): LatestBuild? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.use { input ->
                val out = StringBuilder()
                val buffer = ByteArray(1024)
                while (out.length < MAX_BYTES) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.append(String(buffer, 0, minOf(read, MAX_BYTES - out.length), Charsets.UTF_8))
                }
                out.toString()
            }
            parse(body)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
