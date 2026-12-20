package com.lcpatch

import java.net.HttpURLConnection
import java.net.URL

internal object HttpClient {
    fun open(
        value: String,
        rangeStart: Long? = null,
        accept: String? = null,
        useCaches: Boolean = false
    ): HttpURLConnection = (URL(value).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 60_000
        this.useCaches = useCaches
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "LCPatch/${BuildConfig.VERSION_NAME} (Android)")
        if (accept != null) setRequestProperty("Accept", accept)
        if (rangeStart != null && rangeStart > 0L) {
            setRequestProperty("Range", "bytes=$rangeStart-")
        }
        try {
            val code = responseCode
            // The downloader can restart a stale range request from byte zero.
            require(code in 200..299 || (code == 416 && rangeStart != null && rangeStart > 0)) {
                "伺服器回應 $code"
            }
        } catch (error: Exception) {
            disconnect()
            throw error
        }
    }
}
