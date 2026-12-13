package ru.theairblow.turnable.service

class HttpResponse(val code: Int, val headers: Map<String, String>, val body: String) {
    /** Case-insensitive header lookup. */
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

/** GET [url]. Throws on network errors, not on HTTP error codes. */
expect suspend fun httpGet(url: String, accept: String? = null): HttpResponse
