package app.kaaj.android.push

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PushTargetTest {
    @Test
    fun `a tap requires a complete account device event and application identity`() {
        val keys = listOf("device", "seeker", "application", "event")
        val values = keys.associateWith { UUID.randomUUID().toString() }
        assertEquals(values["application"], PushTarget.from(values)?.application)
        keys.forEach { key ->
            assertNull(PushTarget.from(values - key))
            assertNull(PushTarget.from(values + (key to "malformed")))
        }
    }
}
