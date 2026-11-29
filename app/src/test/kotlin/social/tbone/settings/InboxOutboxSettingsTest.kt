package social.tbone.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class InboxOutboxSettingsTest {
    @Test fun `discovery is off on new and upgraded preferences and persists only explicit choices`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val file = File.createTempFile("outbox-test", ".preferences_pb")
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { file }
            val settings = AppSettings(store, scope)
            assertFalse(settings.inboxOutboxReadsEnabled.value)
            withTimeout(5000) { settings.initialized.first { it } }
            assertFalse(settings.inboxOutboxReadsEnabled.value)
            val previousGlobal = settings.globalRelays.value
            settings.setInboxOutboxReadsEnabled(true)
            withTimeout(5000) { settings.inboxOutboxReadsEnabled.first { it } }
            val restored = AppSettings(store, scope)
            withTimeout(5000) { restored.initialized.first { it } }
            assertTrue(restored.inboxOutboxReadsEnabled.value)
            assertEquals(previousGlobal, restored.globalRelays.value)
            restored.setInboxOutboxReadsEnabled(false)
            withTimeout(5000) { settings.inboxOutboxReadsEnabled.first { !it } }
            val again = AppSettings(store, scope)
            withTimeout(5000) { again.initialized.first { it } }
            assertFalse(again.inboxOutboxReadsEnabled.value)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
            file.delete()
        }
    }
}
