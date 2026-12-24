package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppLanguage
import com.example.core.LauncherStrings
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.HorizonLauncherTheme
import com.example.ui.viewmodel.LauncherUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name matches Miami RP Arabic branding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ميامي ار بي", context.getString(R.string.app_name))
    }

    @Test
    fun `bilingual strings support Arabic RTL and English LTR`() {
        val ar = LauncherStrings.forLanguage(AppLanguage.ARABIC)
        val en = LauncherStrings.forLanguage(AppLanguage.ENGLISH)
        assertTrue(ar.isArabic)
        assertFalse(en.isArabic)
        assertEquals("العب", ar.play)
        assertEquals("PLAY", en.play)
    }

    @Test
    fun `home screen renders primary play button and quick dock controls`() {
        val state = LauncherUiState()
        val strings = LauncherStrings.forLanguage(AppLanguage.ARABIC)
        composeTestRule.setContent {
            HorizonLauncherTheme {
                HomeScreen(
                    state = state,
                    strings = strings,
                    onPlayClick = {},
                    onPlayerBadgeClick = {},
                    onDiscordClick = {},
                    onWebsiteClick = {},
                    onNewsClick = {},
                    onRepairClick = {},
                    onSettingsClick = {},
                    onRefreshStatus = {},
                    onUpdateBadgeClick = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("play_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dock_settings_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dock_news_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dock_repair_button").assertIsDisplayed()
    }
}
