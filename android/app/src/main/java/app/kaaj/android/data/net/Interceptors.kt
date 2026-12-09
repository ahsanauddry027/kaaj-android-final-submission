package app.kaaj.android.data.net

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/** Sends every request to the server address chosen in Settings (default http://10.0.2.2:1027). */
class ServerInterceptor(private val serverUrl: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val server = serverUrl().toHttpUrlOrNull()
            ?: throw ApiException(0, message = "Invalid server address")
        val url = request.url.newBuilder()
            .scheme(server.scheme)
            .host(server.host)
            .port(server.port)
            .build()
        return chain.proceed(request.newBuilder().url(url).build())
    }
}

/** Asks the backend for messages in the app's language (bn or en). */
class LanguageInterceptor(private val language: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("Accept-Language", language()).build())
}

/**
 * Spring Security's CSRF check, done the way the web app does it: the token from the `XSRF-TOKEN`
 * cookie goes back in the `X-XSRF-TOKEN` header on every POST, PUT, PATCH and DELETE.
 * Without a token it first calls GET /api/v1/auth/csrf; after a 403 it fetches a fresh token and
 * retries once (the token changes when someone signs in or out).
 */
class CsrfInterceptor(private val cookies: KaajCookieJar) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method == "GET" || request.method == "HEAD") return chain.proceed(request)

        val token = cookies.csrfToken(request.url) ?: fetchToken(chain)
        val response = chain.proceed(request.withToken(token))
        if (response.code != 403) return response
        // A completed Google exchange consumes its nonce. Preserve the account decision from the backend.
        if (request.url.encodedPath.endsWith("/auth/google/token") &&
            ApiException.fromProblem(403, response.peekBody(8192).string()).code?.startsWith("auth.") == true) return response

        response.close()
        return chain.proceed(request.withToken(fetchToken(chain)))
    }

    private fun fetchToken(chain: Interceptor.Chain): String? {
        val url = chain.request().url.newBuilder().encodedPath(CSRF_PATH).query(null).build()
        chain.proceed(chain.request().newBuilder().url(url).get().build()).close()
        return cookies.csrfToken(url)
    }

    private fun okhttp3.Request.withToken(token: String?) =
        if (token == null) this else newBuilder().header(HEADER, token).build()

    companion object {
        const val CSRF_PATH = "/api/v1/auth/csrf"
        const val HEADER = "X-XSRF-TOKEN"
    }
}

/**
 * A 401 on a normal request means the session ended (the backend restarted, or it timed out):
 * [onExpired] takes the user back to the sign-in screen. Sign-in calls are left alone.
 */
class SessionInterceptor(private val onExpired: () -> Unit) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val path = chain.request().url.encodedPath
        if (response.code == 401 && !path.startsWith("/api/v1/auth/") && path != "/api/v1/me") {
            onExpired()
        }
        return response
    }
}
