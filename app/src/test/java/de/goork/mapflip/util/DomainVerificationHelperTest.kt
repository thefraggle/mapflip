package de.goork.mapflip.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import de.goork.mapflip.ui.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DomainVerificationHelperTest {

    @Test
    fun `domain status info correctly reflects full enablement`() {
        val info = DomainStatusInfo(
            totalHosts = 18,
            enabledHosts = 18,
            unverifiedHosts = emptyList(),
            isFullyEnabled = true,
            isPartiallyEnabled = false
        )

        assertTrue(info.isFullyEnabled)
        assertFalse(info.isPartiallyEnabled)
        assertTrue(info.hasEnabledLinks)
        assertEquals(18, info.totalHosts)
        assertEquals(18, info.enabledHosts)
        assertEquals(0, info.unverifiedHosts.size)
    }

    @Test
    fun `domain status info correctly reflects partial enablement`() {
        val info = DomainStatusInfo(
            totalHosts = 18,
            enabledHosts = 5,
            unverifiedHosts = listOf("wego.here.com", "yandex.ru"),
            isFullyEnabled = false,
            isPartiallyEnabled = true
        )

        assertFalse(info.isFullyEnabled)
        assertTrue(info.isPartiallyEnabled)
        assertTrue(info.hasEnabledLinks)
        assertEquals(18, info.totalHosts)
        assertEquals(5, info.enabledHosts)
        assertEquals(2, info.unverifiedHosts.size)
    }

    @Test
    fun `domain status info correctly reflects zero enablement`() {
        val info = DomainStatusInfo(
            totalHosts = 18,
            enabledHosts = 0,
            unverifiedHosts = listOf("maps.apple.com", "osm.org"),
            isFullyEnabled = false,
            isPartiallyEnabled = false
        )

        assertFalse(info.isFullyEnabled)
        assertFalse(info.isPartiallyEnabled)
        assertFalse(info.hasEnabledLinks)
        assertEquals(0, info.enabledHosts)
    }

    @Test
    fun `getDomainStatus returns null below API 31 without querying port`() {
        var portCalled = false
        val checker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.R,
            port = DomainVerificationPort {
                portCalled = true
                error("Port must not be queried below API 31")
            }
        )

        assertNull(checker.getDomainStatus("de.goork.mapflip"))
        assertNull(checker.checkLinksEnabled("de.goork.mapflip"))
        assertFalse(portCalled)
    }

    @Test
    fun `getDomainStatus returns null when port returns null or empty host map`() {
        val nullPortChecker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort { null }
        )
        assertNull(nullPortChecker.getDomainStatus("de.goork.mapflip"))

        val emptyMapChecker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort {
                RawDomainUserState(isLinkHandlingAllowed = true, hostToStateMap = emptyMap())
            }
        )
        assertNull(emptyMapChecker.getDomainStatus("de.goork.mapflip"))
        assertNull(emptyMapChecker.checkLinksEnabled("de.goork.mapflip"))
    }

    @Test
    fun `getDomainStatus marks all hosts disabled when link handling is disallowed`() {
        val checker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort {
                RawDomainUserState(
                    isLinkHandlingAllowed = false,
                    hostToStateMap = mapOf(
                        "maps.apple.com" to DomainVerificationUserState.DOMAIN_STATE_VERIFIED,
                        "osm.org" to DomainVerificationUserState.DOMAIN_STATE_SELECTED,
                        "wego.here.com" to DomainVerificationUserState.DOMAIN_STATE_NONE
                    )
                )
            }
        )

        val status = checker.getDomainStatus("de.goork.mapflip")!!
        assertEquals(3, status.totalHosts)
        assertEquals(0, status.enabledHosts)
        assertEquals(listOf("maps.apple.com", "osm.org", "wego.here.com"), status.unverifiedHosts)
        assertFalse(status.isFullyEnabled)
        assertFalse(status.isPartiallyEnabled)
        assertFalse(status.hasEnabledLinks)
        assertEquals(false, checker.checkLinksEnabled("de.goork.mapflip"))
    }

    @Test
    fun `getDomainStatus reflects full enablement for SELECTED and VERIFIED states`() {
        val checker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort {
                RawDomainUserState(
                    isLinkHandlingAllowed = true,
                    hostToStateMap = mapOf(
                        "maps.apple.com" to DomainVerificationUserState.DOMAIN_STATE_SELECTED,
                        "osm.org" to DomainVerificationUserState.DOMAIN_STATE_VERIFIED
                    )
                )
            }
        )

        val status = checker.getDomainStatus("de.goork.mapflip")!!
        assertEquals(2, status.totalHosts)
        assertEquals(2, status.enabledHosts)
        assertTrue(status.unverifiedHosts.isEmpty())
        assertTrue(status.isFullyEnabled)
        assertFalse(status.isPartiallyEnabled)
        assertTrue(status.hasEnabledLinks)
        assertEquals(true, checker.checkLinksEnabled("de.goork.mapflip"))
    }

    @Test
    fun `getDomainStatus reflects partial and zero enablement accurately`() {
        val partialChecker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort {
                RawDomainUserState(
                    isLinkHandlingAllowed = true,
                    hostToStateMap = mapOf(
                        "maps.apple.com" to DomainVerificationUserState.DOMAIN_STATE_SELECTED,
                        "osm.org" to DomainVerificationUserState.DOMAIN_STATE_NONE,
                        "wego.here.com" to 1024
                    )
                )
            }
        )

        val partial = partialChecker.getDomainStatus("de.goork.mapflip")!!
        assertEquals(3, partial.totalHosts)
        assertEquals(1, partial.enabledHosts)
        assertEquals(listOf("osm.org", "wego.here.com"), partial.unverifiedHosts)
        assertFalse(partial.isFullyEnabled)
        assertTrue(partial.isPartiallyEnabled)
        assertTrue(partial.hasEnabledLinks)

        val zeroChecker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort {
                RawDomainUserState(
                    isLinkHandlingAllowed = true,
                    hostToStateMap = mapOf(
                        "maps.apple.com" to DomainVerificationUserState.DOMAIN_STATE_NONE,
                        "osm.org" to DomainVerificationUserState.DOMAIN_STATE_NONE
                    )
                )
            }
        )

        val zero = zeroChecker.getDomainStatus("de.goork.mapflip")!!
        assertEquals(2, zero.totalHosts)
        assertEquals(0, zero.enabledHosts)
        assertFalse(zero.isFullyEnabled)
        assertFalse(zero.isPartiallyEnabled)
        assertFalse(zero.hasEnabledLinks)
        assertEquals(false, zeroChecker.checkLinksEnabled("de.goork.mapflip"))
    }

    @Test
    fun `getDomainStatus logs warning and returns null when port throws`() {
        ShadowLog.clear()
        val checker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort { throw SecurityException("boom") }
        )

        assertNull(checker.getDomainStatus("de.goork.mapflip"))
        val logs = ShadowLog.getLogsForTag("MapFlip")
        assertTrue(logs.any { it.msg.contains("domain verification user state", ignoreCase = true) })
    }

    @Test
    fun `buildLinkSettingsIntents returns open by default then app details on API 31+`() {
        val checker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort { null }
        )

        val intents = checker.buildLinkSettingsIntents("de.goork.mapflip", newTask = true)
        assertEquals(2, intents.size)
        assertEquals(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, intents[0].action)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intents[1].action)
        val expectedUri = Uri.parse("package:de.goork.mapflip")
        assertEquals(expectedUri, intents[0].data)
        assertEquals(expectedUri, intents[1].data)
        assertTrue((intents[0].flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((intents[1].flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    fun `buildLinkSettingsIntents returns only app details below API 31`() {
        val checker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.R,
            port = DomainVerificationPort { null }
        )

        val intents = checker.buildLinkSettingsIntents("de.goork.mapflip", newTask = false)
        assertEquals(1, intents.size)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intents[0].action)
        assertEquals(Uri.parse("package:de.goork.mapflip"), intents[0].data)
        assertEquals(0, intents[0].flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Test
    fun `openLinkSettings falls back to app details when primary intent throws ActivityNotFoundException`() {
        val startedIntents = mutableListOf<Intent>()
        val baseContext: Context = RuntimeEnvironment.getApplication()
        val testContext = object : ContextWrapper(baseContext) {
            override fun startActivity(intent: Intent) {
                if (intent.action == Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS) {
                    throw ActivityNotFoundException("Not supported on this ROM")
                }
                startedIntents.add(intent)
            }
        }

        val checker = DomainVerificationChecker(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            port = DomainVerificationPort { null }
        )

        assertTrue(checker.openLinkSettings(testContext))
        assertEquals(1, startedIntents.size)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, startedIntents[0].action)
    }

    @Test
    fun `app strings status formatting returns localized values`() {
        val de = Strings.DE
        val en = Strings.EN

        assertEquals("18 von 18 Links aktiv", de.formatStatusAllActive(18))
        assertEquals("5 von 18 Links aktiv – weitere hinzufügen", de.formatStatusPartial(5, 18))

        assertEquals("18 of 18 links active", en.formatStatusAllActive(18))
        assertEquals("5 of 18 links active – tap to add more", en.formatStatusPartial(5, 18))
    }

    @Test
    fun `all languages have non-blank setup guide strings`() {
        for (item in Strings.SUPPORTED_LANGUAGES) {
            val s = Strings.getStrings(item.code)
            assertTrue("setupSheetTitle missing in ${item.code}", s.setupSheetTitle.isNotBlank())
            assertTrue("setupSheetSubtitle missing in ${item.code}", s.setupSheetSubtitle.isNotBlank())
            assertTrue("setupStep1Title missing in ${item.code}", s.setupStep1Title.isNotBlank())
            assertTrue("setupStep1Desc missing in ${item.code}", s.setupStep1Desc.isNotBlank())
            assertTrue("setupStep2Title missing in ${item.code}", s.setupStep2Title.isNotBlank())
            assertTrue("setupStep2Desc missing in ${item.code}", s.setupStep2Desc.isNotBlank())
            assertTrue("setupStep3Title missing in ${item.code}", s.setupStep3Title.isNotBlank())
            assertTrue("setupStep3Desc missing in ${item.code}", s.setupStep3Desc.isNotBlank())
            assertTrue("setupAltTitle missing in ${item.code}", s.setupAltTitle.isNotBlank())
            assertTrue("setupAltShare missing in ${item.code}", s.setupAltShare.isNotBlank())
            assertTrue("setupAltClipboard missing in ${item.code}", s.setupAltClipboard.isNotBlank())
            assertTrue("setupBtnOpenSettings missing in ${item.code}", s.setupBtnOpenSettings.isNotBlank())
            assertTrue("setupBtnDismiss missing in ${item.code}", s.setupBtnDismiss.isNotBlank())
            assertTrue("setupStatusNone missing in ${item.code}", s.setupStatusNone.isNotBlank())
            assertTrue("menuSetupGuide missing in ${item.code}", s.menuSetupGuide.isNotBlank())
        }
    }
}
