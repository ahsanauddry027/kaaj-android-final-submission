package app.kaaj.android.data

import app.kaaj.android.data.model.SeenNotifications
import app.kaaj.android.data.net.KaajApi
import app.kaaj.android.data.net.apiCall

class NotificationRepository(private val api: KaajApi) {
    suspend fun page(cursor: String?, size: Int) = apiCall { api.notifications(cursor, size) }
    suspend fun hasUnread() = apiCall { api.hasUnreadNotifications() }
    suspend fun seen(ids: List<String>) = apiCall { api.seenNotifications(SeenNotifications(ids)) }
}
