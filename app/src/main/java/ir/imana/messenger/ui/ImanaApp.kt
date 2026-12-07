package ir.imana.messenger.ui

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ir.imana.messenger.R
import ir.imana.messenger.ui.screens.ChatScreen
import ir.imana.messenger.ui.screens.ContactsScreen
import ir.imana.messenger.ui.screens.ConversationsScreen
import ir.imana.messenger.ui.screens.NewMessageScreen
import ir.imana.messenger.ui.screens.SettingsScreen
import ir.imana.messenger.util.PhoneNumbers

enum class Tab(val route: String, val icon: ImageVector, val labelRes: Int) {
    Conversations("conversations", Icons.Filled.Chat, R.string.tab_conversations),
    Contacts("contacts", Icons.Filled.Contacts, R.string.tab_contacts),
    Settings("settings", Icons.Filled.Settings, R.string.tab_settings),
}

private const val ROUTE_CHAT =
    "chat/{threadId}?address={address}&body={body}&extra={extra}&target={target}"
private const val ROUTE_NEW = "new"

private fun chatRoute(
    threadId: Long,
    address: String,
    body: String? = null,
    extra: List<String> = emptyList(),
    target: Long = 0L,
): String {
    val encodedAddress = Uri.encode(address)
    val encodedBody = Uri.encode(body ?: "")
    val encodedExtra = Uri.encode(extra.joinToString(","))
    return "chat/$threadId?address=$encodedAddress&body=$encodedBody&extra=$encodedExtra&target=$target"
}

@Composable
fun ImanaApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val isTab = Tab.entries.any { it.route == currentRoute }

    val pendingTarget by NavigationBus.pending.collectAsState()

    LaunchedEffect(pendingTarget) {
        val target = pendingTarget ?: return@LaunchedEffect
        NavigationBus.consume()
        navController.navigate(chatRoute(target.threadId, target.address, target.body)) {
            launchSingleTop = true
        }
    }

    Scaffold(
        bottomBar = {
            if (isTab) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Tab.Conversations.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Tab.Conversations.route) {
                ConversationsScreen(
                    onOpenChat = { threadId, address ->
                        navController.navigate(chatRoute(threadId, address))
                    },
                    onOpenMessage = { threadId, address, messageId ->
                        navController.navigate(chatRoute(threadId, address, target = messageId))
                    },
                    onNewMessage = { navController.navigate(ROUTE_NEW) },
                    onOpenSettings = { navController.navigate(Tab.Settings.route) },
                )
            }
            composable(Tab.Contacts.route) {
                ContactsScreen(
                    onOpenChat = { address -> navController.navigate(chatRoute(0L, address)) },
                )
            }
            composable(Tab.Settings.route) {
                SettingsScreen()
            }
            composable(ROUTE_NEW) {
                NewMessageScreen(
                    onBack = { navController.popBackStack() },
                    onStart = { recipients ->
                        val first = recipients.firstOrNull() ?: return@NewMessageScreen
                        navController.navigate(
                            chatRoute(0L, first, extra = recipients.drop(1))
                        )
                    },
                )
            }
            composable(
                route = ROUTE_CHAT,
                arguments = listOf(
                    navArgument("threadId") { type = NavType.LongType },
                    navArgument("address") { type = NavType.StringType; defaultValue = "" },
                    navArgument("body") { type = NavType.StringType; defaultValue = "" },
                    navArgument("extra") { type = NavType.StringType; defaultValue = "" },
                    navArgument("target") { type = NavType.LongType; defaultValue = 0L },
                ),
            ) { entry ->
                val threadId = entry.arguments?.getLong("threadId") ?: 0L
                val address = entry.arguments?.getString("address").orEmpty()
                val body = entry.arguments?.getString("body").orEmpty().ifBlank { null }
                val extra = entry.arguments?.getString("extra").orEmpty()
                    .let { PhoneNumbers.splitRecipients(it) }
                ChatScreen(
                    threadId = threadId,
                    address = address,
                    extraRecipients = extra,
                    initialBody = body,
                    targetMessageId = entry.arguments?.getLong("target") ?: 0L,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
