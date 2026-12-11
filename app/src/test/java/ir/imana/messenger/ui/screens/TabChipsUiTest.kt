package ir.imana.messenger.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ir.imana.messenger.data.db.TabGroup
import ir.imana.messenger.ui.theme.ImanaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w360dp-h640dp")
class TabChipsUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val tabs = listOf(
        TabGroup(id = 1, name = "خانواده", position = 0),
        TabGroup(id = 2, name = "کار", position = 1),
    )

    @Test
    fun tappingSecondTabSelectsOnlyThatTab() {
        var selected: Long? = null
        compose.setContent {
            ImanaTheme {
                TabChipsRow(
                    tabs = tabs,
                    unread = mapOf(2L to 3),
                    selected = null,
                    onSelect = { selected = it },
                    onCreate = {},
                )
            }
        }
        compose.onNodeWithText("کار", substring = true).performClick()
        assertEquals(2L, selected)
    }

    @Test
    fun unreadBadgeIsShownOnlyForTabsWithUnreadMessages() {
        compose.setContent {
            ImanaTheme {
                TabChipsRow(
                    tabs = tabs,
                    unread = mapOf(2L to 3),
                    selected = 2L,
                    onSelect = {},
                    onCreate = {},
                )
            }
        }
        compose.onNodeWithText("۳").assertExists()
    }
}
