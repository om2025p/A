package app.privatemedia.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.core.Settings
import app.privatemedia.browser.core.Sites
import app.privatemedia.browser.gallery.GalleryScreen
import app.privatemedia.browser.video.VideoScreen
import app.privatemedia.browser.web.FullscreenVideo
import app.privatemedia.browser.web.WebScreen
import app.privatemedia.browser.web.WebState
import app.privatemedia.browser.web.createWebView
import app.privatemedia.browser.web.restoreScrollNow
import app.privatemedia.browser.web.saveScrollNow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    Home("خانه", Icons.Default.Home),
    Gallery("گالری", Icons.Default.PhotoLibrary),
    Video("ویدیو", Icons.Default.PlayCircle),
    Favorites("ذخیره‌ها", Icons.Default.Bookmark),
    Downloads("دانلودها", Icons.Default.Download),
    Settings("تنظیمات", Icons.Default.Settings),
}

@Composable
fun AppRoot() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val ctx = LocalContext.current
        val activity = ctx.findActivityCompat()
        val scope = rememberCoroutineScope()
        val prefs by Settings.flow.collectAsStateWithLifecycle(initialValue = Prefs())

        var tab by rememberSaveable { mutableStateOf(Tab.Home) }
        val tabStates = rememberSaveableStateHolder()
        val webState = remember { WebState() }
        val activeSiteId = Sites.activeId
        val activeSite = Sites.active
        val webView = remember(webState.crashToken) { createWebView(ctx, webState) }

        LaunchedEffect(prefs) { webState.prefs = prefs }

        // Switching the active site loads that site's last page; its scroll offset is kept
        // per URL, so going back to the previous site restores where it was.
        LaunchedEffect(activeSiteId) {
            if (!Sites.sameHost(webState.currentUrl, activeSite.url)) {
                saveScrollNow(webView, webState)
                webView.loadUrl(Sites.lastUrl(activeSiteId) ?: activeSite.url)
            }
        }

        LaunchedEffect(tab) {
            if (tab == Tab.Home) {
                webView.onResume()
                // The site can scroll itself on visibility changes, so re-apply the saved
                // offset a few times after the page becomes visible again.
                repeat(3) { attempt ->
                    if (attempt > 0) delay(140)
                    restoreScrollNow(webView, webState)
                }
            } else {
                saveScrollNow(webView, webState)
                webView.onPause()
            }
        }

        DisposableEffect(webView) {
            onDispose { runCatching { webView.destroy() } }
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, webView) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) saveScrollNow(webView, webState)
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        BackHandler {
            when {
                FullscreenVideo.isShowing -> FullscreenVideo.exit()
                tab != Tab.Home -> tab = Tab.Home
                webView.canGoBack() -> {
                    saveScrollNow(webView, webState)
                    webView.goBack()
                }
                else -> activity?.finish()
            }
        }

        if (!prefs.ageConfirmed) {
            AgeGate(
                onConfirm = { scope.launch { Settings.setAgeConfirmed(true) } },
                onExit = { activity?.finish() },
            )
        }

        Scaffold(
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // The WebView stays attached for the whole session: detaching and re-attaching it
                // would drop the rendered page and force a full reload on every tab switch.
                WebScreen(
                    webView = webView,
                    state = webState,
                    prefs = prefs,
                    onOpenSettings = { tab = Tab.Settings },
                )

                if (tab != Tab.Home) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        // Each tab keeps its own saveable state (grid/list scroll offset,
                        // dialog flags) so switching tabs never resets the position.
                        tabStates.SaveableStateProvider(tab.name) {
                            when (tab) {
                                Tab.Gallery -> GalleryScreen(prefs)
                                Tab.Video -> VideoScreen(prefs)
                                Tab.Favorites -> FavoritesScreen(prefs)
                                Tab.Downloads -> DownloadsScreen()
                                Tab.Settings -> SettingsScreen(
                                    prefs = prefs,
                                    onClearCache = {
                                        runCatching { webView.clearCache(true) }
                                        runCatching { ctx.cacheDir.deleteRecursively() }
                                    },
                                )
                                Tab.Home -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgeGate(onConfirm: () -> Unit, onExit: () -> Unit) {
    AlertDialog(
        onDismissRequest = { },
        title = { Text("تأیید سن") },
        text = {
            Text(
                "این برنامه فقط برای افراد بزرگسال (۱۸ سال و بالاتر) است. با ادامه، تأیید می‌کنید که " +
                    "بزرگسال هستید و محتوای بزرگسالان را به‌صورت قانونی و با رضایت مشاهده می‌کنید. " +
                    "برنامه هیچ محدودیت سنی یا دسترسی سایتی را دور نمی‌زند."
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("بزرگسال هستم") }
        },
        dismissButton = {
            TextButton(onClick = onExit) { Text("خروج") }
        },
    )
}

private fun android.content.Context.findActivityCompat(): android.app.Activity? {
    var ctx: android.content.Context = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
