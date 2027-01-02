package de.goork.mapflip.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates Baseline Profiles and Startup Profiles for MapFlip against the R8-minified release build.
 * Covers both MainActivity cold start / UI journeys and the RedirectActivity map-link hotpath.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    private val packageName: String
        get() = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "de.goork.mapflip"

    @Test
    fun generateMainActivityAndUiProfile() {
        rule.collect(
            packageName = packageName,
            maxIterations = 8,
            stableIterations = 2,
            includeInStartupProfile = true
        ) {
            pressHome()
            startActivityAndWait()

            device.wait(Until.hasObject(By.text("MapFlip")), 5_000)

            // Scroll main screen to compile Compose layout & card rendering paths
            val scrollable = device.findObject(By.scrollable(true))
            scrollable?.scroll(Direction.DOWN, 0.8f)
            device.waitForIdle()
            scrollable?.scroll(Direction.UP, 0.8f)
            device.waitForIdle()

            // Exercise Link Tester & Settings bottom sheet paths if visible
            device.findObject(By.desc("Settings & About"))?.let { settingsBtn ->
                settingsBtn.click()
                device.waitForIdle()
                device.pressBack()
                device.waitForIdle()
            }
        }
    }

    @Test
    fun generateRedirectHotpathProfile() {
        rule.collect(
            packageName = packageName,
            maxIterations = 8,
            stableIterations = 2,
            includeInStartupProfile = true
        ) {
            pressHome()
            // Warm process via MainActivity first; RedirectActivity finishes immediately in onCreate() when no third-party nav app is installed
            startActivityAndWait()
            device.wait(Until.hasObject(By.text("MapFlip")), 5_000)

            val sampleUrls = listOf(
                "https://maps.apple.com/?ll=52.5200,13.4050&q=Berlin&dirflg=w",
                "https://www.google.com/maps/dir/?api=1&destination=48.137154,11.576124&travelmode=bicycling",
                "https://www.openstreetmap.org/?mlat=50.9413&mlon=6.9583#map=16/50.9413/6.9583",
                "https://mapy.com/en/turisticka?planovani-trasy&rc=9g5xXx9g859g4xXx9g95&rs=coor&rs=coor&mrp=%7B%22c%22%3A132%7D",
                "https://plus.codes/9F4MG972+2V"
            )
            for (url in sampleUrls) {
                device.executeShellCommand(
                    "am start -W -a android.intent.action.VIEW -d '$url' $packageName/.RedirectActivity"
                )
                device.waitForIdle()
            }
        }
    }
}
