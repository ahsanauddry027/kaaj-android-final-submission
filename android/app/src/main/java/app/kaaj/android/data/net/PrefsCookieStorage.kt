package app.kaaj.android.data.net

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.Cookie

/**
 * Saves cookies in the app's private SharedPreferences. The session cookie has no expiry date, so OkHttp
 * would keep it only in memory; storing it here keeps the user signed in after the app is closed.
 */
class PrefsCookieStorage(context: Context) : CookieStorage {

    private val prefs = context.getSharedPreferences("kaaj_cookies", Context.MODE_PRIVATE)

    @Serializable
    private data class Stored(
        val name: String,
        val value: String,
        val expiresAt: Long,
        val domain: String,
        val path: String,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
    )

    private val serializer = ListSerializer(Stored.serializer())

    override fun load(): List<Cookie> {
        val text = prefs.getString(KEY, null) ?: return emptyList()
        val stored = runCatching { Network.json.decodeFromString(serializer, text) }.getOrNull() ?: return emptyList()
        return stored.mapNotNull { s ->
            runCatching {
                Cookie.Builder()
                    .name(s.name)
                    .value(s.value)
                    .expiresAt(s.expiresAt)
                    .path(s.path)
                    .apply {
                        if (s.hostOnly) hostOnlyDomain(s.domain) else domain(s.domain)
                        if (s.secure) secure()
                        if (s.httpOnly) httpOnly()
                    }
                    .build()
            }.getOrNull()
        }
    }

    override fun save(cookies: List<Cookie>) {
        val stored = cookies.map {
            Stored(it.name, it.value, it.expiresAt, it.domain, it.path, it.secure, it.httpOnly, it.hostOnly)
        }
        prefs.edit().putString(KEY, Network.json.encodeToString(serializer, stored)).apply()
    }

    private companion object {
        const val KEY = "cookies"
    }
}
