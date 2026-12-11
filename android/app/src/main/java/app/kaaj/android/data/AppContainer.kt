package app.kaaj.android.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.kaaj.android.BuildConfig
import app.kaaj.android.data.model.Me
import app.kaaj.android.data.net.KaajCookieJar
import app.kaaj.android.data.net.Network
import app.kaaj.android.data.net.PrefsCookieStorage
import app.kaaj.android.push.PushNotifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** Settings kept on the phone: today only the backend's address. */
class AppSettings(context: Context, private val changingServer: () -> Unit = {}) {
    private val prefs = context.getSharedPreferences("kaaj_settings", Context.MODE_PRIVATE)

    /** Emulator: http://10.0.2.2:1027 (your computer). A real phone: your computer's Wi-Fi address. */
    var serverUrl: String
        get() = prefs.getString(KEY_SERVER, null) ?: BuildConfig.DEFAULT_SERVER
        set(value) {
            if (value != serverUrl) changingServer()
            prefs.edit().putString(KEY_SERVER, value).apply()
        }

    private companion object {
        const val KEY_SERVER = "server_url"
    }
}

/** The in-app language switch (বাংলা / English). AppCompat remembers it and recreates the screens. */
object AppLanguage {

    /** "bn", "en", or "" for the phone's own language. */
    fun chosen(): String = AppCompatDelegate.getApplicationLocales()[0]?.language.orEmpty()

    fun choose(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
        )
    }

    /** What the backend should answer in: the chosen language, else the phone's if it is Bangla, else English. */
    fun current(): String = chosen().ifEmpty { if (Locale.getDefault().language == "bn") "bn" else "en" }
}

/** Who is using the app right now. */
sealed interface Session {
    /** Checking for a saved session at start-up. */
    data object Loading : Session
    data object SignedOut : Session
    data class SignedIn(val me: Me) : Session
}

/** Holds the [Session]; the root screen follows [state] to show sign-in or the app for the user's role. */
class SessionManager(private val cookies: KaajCookieJar, private val onChange: (Me?) -> Unit = {}) {
    private val _state = MutableStateFlow<Session>(Session.Loading)
    val state: StateFlow<Session> = _state.asStateFlow()

    private val _expired = MutableStateFlow(false)
    /** True after the server ended the session, until the sign-in screen has said so. */
    val expired: StateFlow<Boolean> = _expired.asStateFlow()

    fun signedIn(me: Me) {
        _expired.value = false
        _state.value = Session.SignedIn(me)
        onChange(me)
    }

    fun signedOut() {
        _state.value = Session.SignedOut
        onChange(null)
    }

    /** A 401 while signed in: the session is gone (for example the backend restarted). */
    fun expire() {
        if (_state.value is Session.SignedIn) {
            cookies.clear()
            _expired.value = true
            signedOut()
        }
    }

    fun expiredNoticeShown() {
        _expired.value = false
    }
}

/**
 * The app's objects, made once in [app.kaaj.android.KaajApp] and handed to the screens through
 * `LocalAppContainer`. A hand-written container: small enough that a DI library isn't needed.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings: AppSettings = AppSettings(appContext) { push.clear() }
    private val cookies = KaajCookieJar(PrefsCookieStorage(appContext))
    val session: SessionManager = SessionManager(cookies) { push.sessionChanged(it) }

    /** One OkHttp client for everything (API calls and file downloads), so the session cookie always goes along. */
    private val client = Network.client(
        cookies = cookies,
        serverUrl = { settings.serverUrl },
        language = AppLanguage::current,
        onSessionExpired = session::expire,
        debug = BuildConfig.DEBUG,
    )
    private val api = Network.api(client)
    val push: PushNotifications = PushNotifications(appContext, api, { settings.serverUrl },
        { (session.state.value as? Session.SignedIn)?.me })

    val auth = AuthRepository(api, cookies) {
        try {
            androidx.credentials.CredentialManager.create(appContext)
                .clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
        } catch (_: androidx.credentials.exceptions.ClearCredentialException) {
            // Signing out locally still succeeds when a credential provider is unavailable.
        }
    }
    val taxonomy = TaxonomyRepository(api)
    val certificates = CertificateRepository(api)
    val employer = EmployerRepository(api)
    val jobs = JobRepository(api)
    val applicants = ApplicantRepository(api)
    val chat = ChatRepository(api)
    val admin = AdminRepository(api)
    val notifications = NotificationRepository(api)
    val seeker = SeekerRepository(api)
    val voice = VoiceRepository(api)
}
