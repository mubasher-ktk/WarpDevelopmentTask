package za.co.warpdevelopment.assessment

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64

private const val EXPECTED_HOST = "recruitment.warpdevelopment.co.za"

class WarpApiClient(
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build(),
    private val requestIntervalMillis: Long = 125,
) {
    private val authenticateUri =
        URI.create("https://recruitment.warpdevelopment.co.za/v2/api/authenticate")

    fun authenticate(username: String, passwords: Sequence<String>): URI {
        require(username == "John") { "This assessment client is restricted to username John." }
        var lastRequestAt = 0L

        for (password in passwords) {
            val elapsed = System.currentTimeMillis() - lastRequestAt
            if (elapsed < requestIntervalMillis) Thread.sleep(requestIntervalMillis - elapsed)

            val credentials = Base64.getEncoder().encodeToString("$username:$password".toByteArray())
            val request = HttpRequest.newBuilder(authenticateUri)
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Basic $credentials")
                .header("Accept", "application/json, text/plain")
                .GET()
                .build()

            lastRequestAt = System.currentTimeMillis()
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            when (response.statusCode()) {
                200 -> return parseUploadUri(response.body())
                401 -> Unit
                429 -> {
                    val retrySeconds = response.headers().firstValue("Retry-After")
                        .map(String::toLongOrNull).orElse(null) ?: 2L
                    Thread.sleep(retrySeconds.coerceIn(1, 60) * 1_000)
                }
                else -> error("Authentication stopped: HTTP ${response.statusCode()}.")
            }
        }
        error("None of the generated passwords authenticated successfully.")
    }

    fun upload(uri: URI, payload: SubmissionPayload): String {
        validateUploadUri(uri)
        val request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofMinutes(2))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/plain")
            .POST(HttpRequest.BodyPublishers.ofString(payload.toJson()))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() in 200..299) {
            "Upload failed with HTTP ${response.statusCode()}: ${response.body().take(300)}"
        }
        return response.body()
    }

    private fun parseUploadUri(body: String): URI {
        val match = Regex("""https://recruitment\.warpdevelopment\.co\.za/v2/api/upload/[^"'\s\\]+/?""")
            .find(body)?.value ?: error("Authentication succeeded, but no valid upload URL was returned.")
        return URI.create(match).also(::validateUploadUri)
    }

    private fun validateUploadUri(uri: URI) {
        require(uri.scheme == "https" && uri.host == EXPECTED_HOST) { "Unexpected upload host." }
        require(uri.path.startsWith("/v2/api/upload/")) { "Unexpected upload path." }
        require(uri.userInfo == null && uri.fragment == null) { "Malformed upload URL." }
    }
}

data class SubmissionPayload(
    val data: String,
    val name: String,
    val surname: String,
    val email: String,
) {
    fun toJson(): String =
        """{"data":"${data.jsonEscape()}","name":"${name.jsonEscape()}","surname":"${surname.jsonEscape()}","email":"${email.jsonEscape()}"}"""

    private fun String.jsonEscape(): String = buildString {
        this@jsonEscape.forEach { character ->
            when (character) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (character.code < 0x20) append("\\u%04x".format(character.code)) else append(character)
            }
        }
    }
}
