package com.universalremote.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.universalremote.core.model.RemoteKey
import com.universalremote.protocols.ir.IrDecoder
import com.universalremote.protocols.ir.IrProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the real app, with its real database and catalog, from the home screen to a transmitted signal. */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class AppFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(shadows = [FakeIrBlaster::class])
    fun `add a Samsung TV, confirm its codes and use the remote`() {
        waitFor(hasText("Phone IR blaster ready"))
        shot("home_empty")
        compose.onNode(hasText("Add remote")).performClick()
        tap("TV")
        waitFor(hasText("Search brands"))
        shot("setup_brand")
        compose.onNode(hasSetTextAction()).performTextInput("samsu")
        tap("Samsung")
        waitFor(hasText("Continue"))
        shot("setup_connection")
        tap("Continue")

        // "Yes" may only be possible after the button was actually sent.
        var tests = 0
        while (compose.onAllNodes(hasText("Save remote")).fetchSemanticsNodes().isEmpty()) {
            val before = sentCount()
            waitFor(TEST_BUTTON)
            compose.onNode(TEST_BUTTON).performClick()
            compose.waitUntil(5_000) { sentCount() > before }
            compose.waitForIdle()
            if (tests == 0) shot("setup_test")
            tap("Yes")
            compose.waitForIdle()
            assertTrue("Setup asks for too many tests", ++tests < 8)
        }
        shot("setup_name")
        tap("Bedroom")
        tap("Save remote")

        waitFor(hasContentDescription(RemoteKey.VOLUME_UP.label))
        shot("remote")
        val before = sentCount()
        compose.onNode(hasContentDescription(RemoteKey.VOLUME_UP.label)).performClick()
        compose.waitUntil(5_000) { sentCount() > before }
        val (carrier, pattern) = FakeIrBlaster.sent.last()
        assertTrue(carrier in 36_000..40_000)
        assertEquals(IrProtocol.SAMSUNG32, IrDecoder.decode(pattern.toList())?.protocol)

        compose.onNode(hasContentDescription("Navigate up")).performClick()
        waitFor(hasText("Samsung TV"))
        waitFor(hasText("Bedroom"))
        shot("home")
        compose.onNode(hasSetTextAction()).performTextInput("sony")
        waitFor(hasText("Sony TV"))
        shot("home_search")
    }

    @Test
    fun `a phone without an IR blaster is told so`() {
        waitFor(hasText("This phone can't send infrared"))
        tap("This phone can't send infrared")
        waitFor(hasText("Phone IR blaster"))
        shot("connections")
    }

    @Test
    fun `an Android TV can be set up without infrared`() {
        compose.onNode(hasText("Add remote")).performClick()
        tap("TV")
        tap("Android TV or Google TV")
        waitFor(hasText("TV not in the list?"))
        shot("wifi_search")
        compose.onNode(hasText("Check my network") and hasClickAction()).performScrollTo().performClick()
        waitFor(hasText("Share this report"))
        compose.waitForIdle()
        compose.onNode(hasText("Share this report")).assertIsDisplayed()
        shot("network_report")
        compose.onNode(hasContentDescription("Navigate up")).performClick()
        waitFor(hasText("Search brands"))
    }

    @Test
    @Config(shadows = [FakeIrBlaster::class])
    fun `when a brand's only code fails, the other brands' codes are offered`() {
        compose.onNode(hasText("Add remote")).performClick()
        tap("TV")
        waitFor(hasText("Search brands"))
        compose.onNode(hasSetTextAction()).performTextInput("thomson")
        tap("Thomson")
        tap("Continue")
        failTest()
        shot("codes_failed")
        tap("Try codes from other brands")
        failTest()
        waitFor(TEST_BUTTON)
    }

    private fun failTest() {
        val before = sentCount()
        waitFor(TEST_BUTTON)
        compose.onNode(TEST_BUTTON).performClick()
        compose.waitUntil(5_000) { sentCount() > before }
        tap("No, next")
    }

    @Test
    fun `settings show the theme and the data sources`() {
        compose.onNode(hasContentDescription("Settings")).performClick()
        waitFor(hasText("Everything stays on this phone"))
        waitFor(hasText("SmartIR", substring = true))
        shot("settings")
        tap("Dark")
        waitFor(hasText("Dark") and isSelected())
        shot("settings_dark")
    }

    @Test
    fun `the licence texts are included`() {
        val assets = compose.activity.assets
        listOf("MIT" to "Permission is hereby granted", "Apache-2.0" to "END OF TERMS AND CONDITIONS").forEach { (name, expected) ->
            val text = assets.open("licenses/$name.txt").bufferedReader().use { it.readText() }
            assertTrue("$name is incomplete", expected in text)
        }
    }

    private fun sentCount() = synchronized(FakeIrBlaster.sent) { FakeIrBlaster.sent.size }

    private fun waitFor(matcher: SemanticsMatcher) = compose.waitUntil(10_000) {
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) {
        val matcher = hasText(text) and hasClickAction() and isEnabled()
        waitFor(matcher)
        compose.onNode(matcher).performClick()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/$name.png")
    }

    private companion object {
        /** The round button on the test screen is labelled with whichever key is being tried. */
        val TEST_BUTTON = RemoteKey.entries.map { hasText(it.label) }.reduce { any, next -> any or next } and hasClickAction()
    }
}
