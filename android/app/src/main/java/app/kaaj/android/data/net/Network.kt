package app.kaaj.android.data.net

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * A failed API call, in one shape for every screen.
 *
 * [status] is the HTTP status, or 0 when the server could not be reached ([isNetwork]).
 * [code] and [message] come from the backend's ProblemDetail (`code`, `detail`, already in the app's
 * language); [fieldErrors] are the form errors by field name (`errors`).
 * It is an IOException so the OkHttp interceptors may throw it too.
 */
class ApiException(
    val status: Int,
    val code: String? = null,
    message: String? = null,
    val fieldErrors: Map<String, String> = emptyMap(),
    cause: Throwable? = null,
) : IOException(message, cause) {
    val isNetwork: Boolean get() = status == 0

    companion object {
        /** Turns a ProblemDetail body (RFC 9457) into an ApiException. */
        fun fromProblem(status: Int, body: String?): ApiException {
            val json = body?.takeIf { it.isNotBlank() }?.let {
                runCatching { Network.json.parseToJsonElement(it).jsonObject }.getOrNull()
            }
            val code = (json?.get("code") as? JsonPrimitive)?.contentOrNull
            val detail = (json?.get("detail") as? JsonPrimitive)?.contentOrNull
            val errors = (json?.get("errors") as? JsonObject)
                ?.mapNotNull { (field, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { field to it } }
                ?.toMap()
                .orEmpty()
            return ApiException(status, code, detail, errors)
        }
    }
}

/** The OkHttp client, JSON settings and Retrofit API shared by the whole app. */
object Network {

    /**
     * Lenient on purpose: unknown fields are ignored and missing ones take their defaults, so the app keeps
     * working when the backend adds fields (Doc/Guides/01_One_Backend_Two_Apps.md, section 4.7).
     */
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * A placeholder: [ServerInterceptor] replaces scheme, host and port with the address from Settings
     * on every request, so the address can change without rebuilding Retrofit.
     */
    const val PLACEHOLDER_BASE = "http://kaaj.server/api/v1/"

    fun client(
        cookies: KaajCookieJar,
        serverUrl: () -> String,
        language: () -> String,
        onSessionExpired: () -> Unit,
        debug: Boolean,
    ): OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookies)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        // Order matters: the address is fixed first, so the CSRF cookie is read for the real server.
        .addInterceptor(ServerInterceptor(serverUrl))
        .addInterceptor { chain ->
            val request = chain.request()
            val timed = if (request.url.encodedPath == "/api/v1/me/voice-profile/transcribe")
                chain.withReadTimeout(100, TimeUnit.SECONDS) else chain
            timed.proceed(request)
        }
        .addInterceptor(LanguageInterceptor(language))
        .addInterceptor(CsrfInterceptor(cookies))
        .addInterceptor(SessionInterceptor(onSessionExpired))
        .apply {
            if (debug) {
                addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            }
        }
        .build()

    fun api(client: OkHttpClient): KaajApi = Retrofit.Builder()
        .baseUrl(PLACEHOLDER_BASE)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(KaajApi::class.java)
}

/**
 * Runs one API call and turns every failure into an [ApiException]: an error answer becomes its
 * ProblemDetail, a dropped connection becomes status 0, and an answer the app can't read becomes -1.
 */
suspend fun <T> apiCall(block: suspend () -> T): T = try {
    block()
} catch (e: ApiException) {
    throw e
} catch (e: HttpException) {
    throw ApiException.fromProblem(e.code(), runCatching { e.response()?.errorBody()?.string() }.getOrNull())
} catch (e: SerializationException) {
    throw ApiException(-1, cause = e)
} catch (e: IOException) {
    throw ApiException(0, cause = e)
}
