package org.muzzzlo.player.core.network

import java.net.HttpURLConnection
import java.net.URL

/** [HttpTransport] on `HttpURLConnection` of the platform: no new dependency (task 2.8.7). */
internal class UrlConnectionTransport : HttpTransport {
    override fun send(request: HttpRequest): HttpResponse {
        val connection = URL(request.url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.instanceFollowRedirects = true
        request.headers.forEach(connection::setRequestProperty)
        val status = connection.responseCode
        val body = if (status == HttpURLConnection.HTTP_OK) connection.inputStream else null
        return HttpResponse(status, body?.let { DisconnectingStream(it, connection) })
    }

    /** Closes the connection together with the body. */
    private class DisconnectingStream(
        private val inner: java.io.InputStream,
        private val connection: HttpURLConnection,
    ) : java.io.FilterInputStream(inner) {
        override fun close() {
            try {
                inner.close()
            } finally {
                connection.disconnect()
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 10_000
    }
}
