package ir.imana.messenger.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.mutableStateListOf
import ir.imana.messenger.data.db.TabGroup
import ir.imana.messenger.data.model.Conversation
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

    @Test
    fun tappingContactNameAddsItToTheTab() {
        val conversations = listOf(
            Conversation(11, "09121110011", "مامان", "سلام", 1_000, 0),
            Conversation(22, "09122220022", "همکار", "فایل", 2_000, 0),
            Conversation(33, "09123330033", "دکتر", "نوبت", 3_000, 0),
        )
        val chosen = mutableStateListOf<Long>()
        compose.setContent {
            ImanaTheme {
                MembersPickerContent(
                    tabName = "کار",
                    conversations = conversations,
                    isMember = { it.threadId in chosen },
                    onToggle = { c ->
                        if (c.threadId in chosen) chosen.remove(c.threadId) else chosen.add(c.threadId)
                    },
                    onClose = {},
                )
            }
        }

        compose.onNodeWithText("مامان").performClick()
        compose.onNodeWithText("دکتر").performClick()

        assertEquals(listOf(11L, 33L), chosen.toList())
        compose.onNodeWithText("۲ مخاطب در این تب").assertExists()
    }

    @Test
    fun tappingTheSameContactTwiceRemovesIt() {
        val conversations = listOf(Conversation(11, "09121110011", "مامان", "سلام", 1_000, 0))
        val chosen = mutableStateListOf<Long>()
        compose.setContent {
            ImanaTheme {
                MembersPickerContent(
                    tabName = "کار",
                    conversations = conversations,
                    isMember = { it.threadId in chosen },
                    onToggle = { c ->
                        if (c.threadId in chosen) chosen.remove(c.threadId) else chosen.add(c.threadId)
                    },
                    onClose = {},
                )
            }
        }

        compose.onNodeWithText("مامان").performClick()
        assertEquals(listOf(11L), chosen.toList())
        compose.onNodeWithText("مامان").performClick()
        assertEquals(emptyList<Long>(), chosen.toList())
    }
}
