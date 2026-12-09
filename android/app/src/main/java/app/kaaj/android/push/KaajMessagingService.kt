package app.kaaj.android.push

import app.kaaj.android.KaajApp
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking

class KaajMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // Firebase invokes this on a worker thread; finish persisting the replacement before returning.
        runBlocking { (application as KaajApp).container.push.refresh(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        (application as KaajApp).container.push.show(message.data)
    }
}
