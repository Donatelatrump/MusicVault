package com.musicvault.app.providers

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musicvault.app.settings.AppPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies offline mode short-circuits before any provider/network work. */
@RunWith(AndroidJUnit4::class)
class ProvidersOfflineTest {
    @Test fun offlineModeRejectsStreamResolutionAndDownloadWithoutNetwork() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = AppPreferences.prefs(context)
        val wasOffline = prefs.getBoolean("offline_mode", false)
        prefs.edit().putBoolean("offline_mode", true).commit()
        try {
            AppPreferences.awaitReady(context)
            Providers.init(context)

            val stream = Providers.resolveStream(
                name = "Canción de prueba",
                author = "Artista de prueba",
                sourceUrl = "https://www.youtube.com/watch?v=abcdefghijk",
                cacheKey = "offline-test"
            )
            assertNull(stream)
            val failure = Providers.lastFailure.value
            assertNotNull(failure)
            assertEquals(ProviderErrorKind.OFFLINE, failure!!.kind)
            assertEquals(ProviderAction.RECONNECT, failure.action)

            val result = Providers.download(
                name = "Canción de prueba",
                author = "Artista de prueba",
                requestId = null
            )
            assertTrue(result is ProviderResult.Error)
            val error = result as ProviderResult.Error
            assertEquals(ProviderErrorKind.OFFLINE, error.failure?.kind)
            assertTrue(error.message.contains("sin conexión", ignoreCase = true))
        } finally {
            prefs.edit().putBoolean("offline_mode", wasOffline).commit()
        }
    }
}
