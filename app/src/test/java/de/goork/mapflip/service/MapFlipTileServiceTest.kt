package de.goork.mapflip.service

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationUserState
import android.os.Build
import android.service.quicksettings.Tile
import de.goork.mapflip.data.PreferencesRepository
import de.goork.mapflip.util.DomainVerificationChecker
import de.goork.mapflip.util.DomainVerificationPort
import de.goork.mapflip.util.RawDomainUserState
import io.mockk.every
import io.mockk.spyk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapFlipTileServiceTest {

    private lateinit var repository: PreferencesRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        repository = PreferencesRepository.getInstance(context)
        repository.unpause()
    }

    private fun checkerWithLinksEnabled(enabled: Boolean): DomainVerificationChecker {
        val state = if (enabled) {
            DomainVerificationUserState.DOMAIN_STATE_VERIFIED
        } else {
            DomainVerificationUserState.DOMAIN_STATE_NONE
        }
        return DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort {
                RawDomainUserState(
                    isLinkHandlingAllowed = enabled,
                    hostToStateMap = mapOf("maps.apple.com" to state)
                )
            }
        )
    }

    private fun createSpiedService(linksEnabled: Boolean): MapFlipTileService {
        val controller = Robolectric.buildService(MapFlipTileService::class.java)
        val rawService = controller.create().get().apply {
            domainCheckerProvider = { checkerWithLinksEnabled(linksEnabled) }
        }
        return spyk(rawService) {
            every { startActivityAndCollapse(any<PendingIntent>()) } returns Unit
            every { @Suppress("DEPRECATION") startActivityAndCollapse(any<Intent>()) } returns Unit
        }
    }

    @Test
    fun testOnStartListeningUpdatesTileActive() {
        val service = createSpiedService(linksEnabled = true)
        val tile = service.qsTile
        if (tile != null) {
            service.onStartListening()
            assertEquals(Tile.STATE_ACTIVE, tile.state)
        }
    }

    @Test
    fun testOnStartListeningUpdatesTilePaused() {
        repository.pauseIndefinitely()
        val service = createSpiedService(linksEnabled = true)
        val tile = service.qsTile
        if (tile != null) {
            service.onStartListening()
            assertEquals(Tile.STATE_INACTIVE, tile.state)
        }
    }

    @Test
    fun testOnClickWhenPausedAndLinksEnabledUnpauses() {
        repository.pauseIndefinitely()
        assertTrue(repository.isCurrentlyPaused())

        val service = createSpiedService(linksEnabled = true)
        service.onClick()
        assertFalse(repository.isCurrentlyPaused())
    }

    @Test
    fun testOnClickWhenLinksDisabledOpensSettingsAndKeepsPauseState() {
        repository.pauseIndefinitely()
        assertTrue(repository.isCurrentlyPaused())

        val service = createSpiedService(linksEnabled = false)
        service.onClick()
        assertTrue(repository.isCurrentlyPaused())
        verify(exactly = 1) { service.startActivityAndCollapse(any<PendingIntent>()) }
    }

    @Test
    fun testOnClickWhenLinksDisabledFallsBackWhenPrimarySettingsIntentFails() {
        repository.pauseIndefinitely()
        val controller = Robolectric.buildService(MapFlipTileService::class.java)
        val rawService = controller.create().get().apply {
            domainCheckerProvider = { checkerWithLinksEnabled(false) }
        }
        val service = spyk(rawService) {
            var attempts = 0
            every { startActivityAndCollapse(any<PendingIntent>()) } answers {
                attempts++
                if (attempts == 1) throw RuntimeException("Open-by-default unavailable")
            }
            every { @Suppress("DEPRECATION") startActivityAndCollapse(any<Intent>()) } returns Unit
        }

        service.onClick()
        verify(exactly = 2) { service.startActivityAndCollapse(any<PendingIntent>()) }
    }

    @Test
    fun testOnClickWhenActiveLaunchesPauseDialog() {
        repository.unpause()

        val service = createSpiedService(linksEnabled = true)
        service.onClick()
        verify(exactly = 1) { service.startActivityAndCollapse(any<PendingIntent>()) }
    }
}
