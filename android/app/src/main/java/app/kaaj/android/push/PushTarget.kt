package app.kaaj.android.push

import java.util.UUID

data class PushTarget(val device: String, val seeker: String, val application: String, val event: String) {
    companion object {
        fun from(data: Map<String, String>): PushTarget? {
            fun id(key: String): String? = data[key]?.takeIf {
                it.length == 36 && runCatching { UUID.fromString(it).toString().equals(it, ignoreCase = true) }.getOrDefault(false)
            }
            return PushTarget(id("device") ?: return null, id("seeker") ?: return null,
                id("application") ?: return null, id("event") ?: return null)
        }
    }
}
