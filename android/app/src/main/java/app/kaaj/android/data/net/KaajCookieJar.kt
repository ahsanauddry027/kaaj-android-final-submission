package app.kaaj.android.data.net

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/** Where [KaajCookieJar] keeps its cookies between app starts. */
interface CookieStorage {
    fun load(): List<Cookie>
    fun save(cookies: List<Cookie>)
}

/** Keeps cookies in memory only (unit tests). */
class MemoryCookieStorage : CookieStorage {
    private var cookies: List<Cookie> = emptyList()
    override fun load(): List<Cookie> = cookies
    override fun save(cookies: List<Cookie>) {
        this.cookies = cookies
    }
}

/**
 * The phone's cookie store, which a browser has built in. It keeps the backend's session cookie
 * (`JSESSIONID`) and the CSRF cookie (`XSRF-TOKEN`), and saves them through [storage] so the user
 * stays signed in after closing the app.
 */
class KaajCookieJar(private val storage: CookieStorage) : CookieJar {

    private val lock = Any()
    private var cookies: MutableList<Cookie>? = null

    private fun all(): MutableList<Cookie> =
        cookies ?: storage.load().filterNot { it.expired() }.toMutableList().also { cookies = it }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            val list = all()
            for (cookie in cookies) {
                // A new cookie replaces the old one with the same name, domain and path; an expired one deletes it.
                list.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                if (!cookie.expired()) list.add(cookie)
            }
            storage.save(list.toList())
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val list = all()
        if (list.removeAll { it.expired() }) storage.save(list.toList())
        list.filter { it.matches(url) }
    }

    /** The CSRF token Spring Security set for this server, if there is one. */
    fun csrfToken(url: HttpUrl): String? = loadForRequest(url).lastOrNull { it.name == CSRF_COOKIE }?.value

    /** Forgets every cookie (signing out). */
    fun clear() = synchronized(lock) {
        cookies = mutableListOf()
        storage.save(emptyList())
    }

    private fun Cookie.expired(): Boolean = expiresAt < System.currentTimeMillis()

    companion object {
        const val CSRF_COOKIE = "XSRF-TOKEN"
    }
}
