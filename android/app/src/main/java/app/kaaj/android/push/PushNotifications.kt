package app.kaaj.android.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.kaaj.android.MainActivity
import app.kaaj.android.R
import app.kaaj.android.data.model.Me
import app.kaaj.android.data.model.PushRegistration
import app.kaaj.android.data.model.Role
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.data.net.KaajApi
import app.kaaj.android.data.net.apiCall
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PushNotifications(
    private val context: Context,
    private val api: KaajApi,
    private val server: () -> String,
    private val signedIn: () -> Me?,
) {
    private val prefs = context.getSharedPreferences("kaaj_push", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val writes = Mutex()
    val configured get() = FirebaseApp.getApps(context).isNotEmpty()

    fun prepareChannel() {
        manager.createNotificationChannel(NotificationChannel(CHANNEL,
            ContextCompat.getContextForLanguage(context).getString(R.string.application_updates), NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun allowed(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun enabledFor(owner: String): Boolean = prefs.getString("owner", null) == owner &&
        prefs.getString("server", null) == server() && prefs.contains("device")

    @Synchronized
    fun clear() {
        prefs.edit().clear().commit()
        manager.cancelAll()
    }

    @Synchronized
    fun sessionChanged(me: Me?) {
        if (prefs.contains("device") && (me?.role != Role.SEEKER || !enabledFor(me.id))) clear()
    }

    private suspend fun token(): String = suspendCancellableCoroutine { continuation ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (continuation.isActive) {
                if (task.isSuccessful) continuation.resume(task.result)
                else continuation.resumeWithException(task.exception ?: IllegalStateException("Firebase token unavailable"))
            }
        }
    }

    suspend fun enable(owner: String): Boolean = writes.withLock {
        if (!configured || !allowed() || signedIn()?.id != owner) return false
        val host = server()
        val id = prefs.getString("device", null)?.takeIf { enabledFor(owner) } ?: UUID.randomUUID().toString()
        try {
            apiCall { api.registerPush(id, PushRegistration(owner, token())) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        }
        synchronized(this) {
            if (signedIn()?.id != owner || server() != host) return false
            prefs.edit().putString("device", id).putString("owner", owner).putString("server", host).commit()
        }
    }

    suspend fun refresh(token: String? = null) = writes.withLock {
        val owner = prefs.getString("owner", null) ?: return
        val id = prefs.getString("device", null) ?: return
        if (!configured || !enabledFor(owner) || !allowed()) return
        try {
            apiCall { api.registerPush(id, PushRegistration(owner, token ?: this.token())) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Retry on the next foreground session or Firebase token refresh.
        }
    }

    suspend fun disable() = writes.withLock {
        val id = prefs.getString("device", null)
        val sameServer = prefs.getString("server", null) == server()
        clear()
        if (sameServer && id != null) {
            try { apiCall { api.removePush(id) } } catch (_: ApiException) {
                // Delivery and taps are already blocked locally, including on offline sign-out.
            }
        }
    }

    fun accepts(target: PushTarget): Boolean =
        enabledFor(target.seeker) && prefs.getString("device", null) == target.device

    @Synchronized
    fun show(data: Map<String, String>) {
        val target = PushTarget.from(data) ?: return
        if (!accepts(target) || !allowed()) return
        val status = when (data["status"]) {
            "SHORTLISTED" -> R.string.app_status_shortlisted
            "INTERVIEW" -> R.string.app_status_interview
            "HIRED" -> R.string.app_status_hired
            "DECLINED" -> R.string.app_status_declined
            else -> return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = OPEN
            this.data = Uri.Builder().scheme("kaaj").authority("application-update").appendPath(target.event).build()
            for ((key, value) in data) putExtra(key, value)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val tap = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val local = ContextCompat.getContextForLanguage(context)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_work).setContentTitle(local.getString(R.string.application_updates))
            .setContentText(local.getString(status)).setContentIntent(tap).setAutoCancel(true)
            .setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        try { manager.notify(target.event, 1, notification) } catch (_: SecurityException) {
            // Permission changed between checking and posting.
        }
    }

    companion object {
        const val OPEN = "app.kaaj.android.OPEN_APPLICATION_UPDATE"
        private const val CHANNEL = "application_updates"
        fun target(intent: Intent?): PushTarget? {
            if (intent?.action != OPEN) return null
            return PushTarget.from(listOf("device", "seeker", "application", "event").associateWith {
                intent.getStringExtra(it).orEmpty()
            })
        }
    }
}
