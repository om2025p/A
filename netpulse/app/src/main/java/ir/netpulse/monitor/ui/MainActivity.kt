package ir.netpulse.monitor.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.netpulse.monitor.NetPulseApp
import ir.netpulse.monitor.domain.Format
import ir.netpulse.monitor.export.Exporter
import ir.netpulse.monitor.ui.screens.AlertsScreen
import ir.netpulse.monitor.ui.screens.AppsScreen
import ir.netpulse.monitor.ui.screens.DashboardScreen
import ir.netpulse.monitor.ui.screens.ReportsScreen
import ir.netpulse.monitor.ui.screens.SetupScreen
import ir.netpulse.monitor.ui.theme.NetPulseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

class MainActivity : ComponentActivity() {

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val model: MainViewModel = viewModel()
            val state by model.state.collectAsState()
            NetPulseTheme(themeMode = state.themeMode) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                        AppShell(
                            model = model,
                            state = state,
                            requestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private enum class Tab(val title: String) {
    DASHBOARD("داشبورد"),
    REPORTS("گزارش‌ها"),
    APPS("اپ‌ها"),
    ALERTS("هشدارها"),
    SETTINGS("تنظیمات"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppShell(
    model: MainViewModel,
    state: UiState,
    requestNotifications: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(-1) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        model.refresh()
        model.sampleNow()
    }

    LaunchedEffect(state.loading, state.plan) {
        if (!state.loading && tab < 0) {
            tab = if (state.plan == null) 4 else 0
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.plan?.name ?: "نت‌پالس", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (state.plan != null) {
                                "باقی‌مانده ${Format.bytes(state.remainingBytes)} · ${Format.fa(state.daysLeft.toInt())} روز"
                            } else {
                                "بسته‌ای تعریف نشده"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { model.sampleNow() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "به‌روزرسانی")
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = {
                            Icon(
                                when (item) {
                                    Tab.DASHBOARD -> Icons.Filled.Dashboard
                                    Tab.REPORTS -> Icons.Filled.BarChart
                                    Tab.APPS -> Icons.Filled.Apps
                                    Tab.ALERTS -> Icons.Filled.Notifications
                                    Tab.SETTINGS -> Icons.Filled.Settings
                                },
                                contentDescription = item.title,
                            )
                        },
                        label = { Text(item.title) },
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                tab < 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                else -> when (Tab.entries[tab]) {
                    Tab.DASHBOARD -> DashboardScreen(
                        state = state,
                        onSample = { model.sampleNow() },
                        onGrantAccess = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        },
                    )

                    Tab.REPORTS -> ReportsScreen(state)

                    Tab.APPS -> AppsScreen(state)

                    Tab.ALERTS -> AlertsScreen(state)

                    Tab.SETTINGS -> SetupScreen(
                        state = state,
                        onCreatePlan = { name, bytes, days, mobile, wifi ->
                            model.createPlan(name, bytes, days, mobile, wifi)
                        },
                        onGrantAccess = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        },
                        onExport = {
                            scope.launch(Dispatchers.IO) {
                                val plan = state.plan ?: return@launch
                                val points = NetPulseApp.graph?.repository?.points(
                                    plan.id,
                                    plan.startAt,
                                    System.currentTimeMillis(),
                                ) ?: emptyList()
                                val file = Exporter.exportCsv(context, plan, points)
                                scope.launch(Dispatchers.Main) { Exporter.share(context, file) }
                            }
                        },
                        onTheme = { model.setTheme(it) },
                        onRequestNotifications = requestNotifications,
                    )
                }
            }
        }
    }
}
