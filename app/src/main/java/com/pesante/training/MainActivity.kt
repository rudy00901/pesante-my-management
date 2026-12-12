package com.pesante.training

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pesante.training.ui.screens.ConnectScreen
import com.pesante.training.ui.screens.EditorScreen
import com.pesante.training.ui.screens.HomeScreen
import com.pesante.training.ui.screens.LiftsScreen
import com.pesante.training.ui.screens.LogScreen
import com.pesante.training.ui.screens.SettingsScreen
import com.pesante.training.ui.theme.LocalP
import com.pesante.training.ui.theme.PesanteTheme
import com.pesante.training.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        setContent {
            var theme by remember { mutableStateOf(runCatching { ThemeMode.valueOf(prefs.getString("theme", "AUTO")!!) }.getOrDefault(ThemeMode.AUTO)) }
            PesanteTheme(theme) {
                App(vm, theme) { theme = it; prefs.edit().putString("theme", it.name).apply() }
            }
        }
    }
}

private data class Tab(val route: String, val icon: String, val label: String, val title: String?)

private val TABS = listOf(
    Tab("home", "⌂", "홈", null),
    Tab("lifts", "🏋", "3대 기록", "3대 기록"),
    Tab("log", "📅", "훈련 일지", "훈련 일지"),
    Tab("settings", "⚙", "설정", "설정"),
)

private fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo("home") { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: AppViewModel, theme: ThemeMode, onTheme: (ThemeMode) -> Unit) {
    val p = LocalP.current
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val conn by vm.conn.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    val workouts by vm.workouts.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val tab = TABS.firstOrNull { it.route == route }
    var addRecord by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { vm.messages.collect { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(it) } }
    // 앱으로 돌아올 때마다 서버에서 새로 받아 옴 (PC 웹 화면에서 바꾼 기록도 보이게)
    LifecycleResumeEffect(Unit) { vm.refreshQuietly(); onPauseOrDispose { } }

    if (conn != Conn.Ready) {
        Scaffold(containerColor = p.page, snackbarHost = { SnackbarHost(snack) }) { pad ->
            Box(Modifier.padding(pad)) { ConnectScreen(vm, conn, busy) }
        }
        return
    }

    Scaffold(
        containerColor = p.page,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            if (tab != null) TopAppBar(
                title = {
                    if (tab.title == null) Text("PESANTE", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, fontSize = 16.sp)
                    else Text(tab.title, fontWeight = FontWeight.Bold)
                },
                actions = {
                    if (tab.route == "lifts") Button({ addRecord++ }, shape = RoundedCornerShape(10.dp), modifier = Modifier.padding(end = 8.dp)) { Text("+ 측정 기록") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.page),
            )
        },
        bottomBar = {
            if (tab != null) NavigationBar(containerColor = p.surface) {
                TABS.forEach { t ->
                    NavigationBarItem(
                        selected = t.route == route,
                        onClick = { nav.goTab(t.route) },
                        icon = { Text(t.icon, fontSize = 19.sp) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = p.surface2, selectedTextColor = p.text, unselectedTextColor = p.muted),
                    )
                }
            }
        },
        floatingActionButton = {
            if (route == "log") ExtendedFloatingActionButton(
                onClick = { nav.navigate("editor") }, containerColor = p.primary, contentColor = p.onPrimary, shape = RoundedCornerShape(99.dp),
            ) { Text("+ 훈련 기록", fontWeight = FontWeight.Bold) }
        },
    ) { pad ->
        val r = records
        val w = workouts
        if (r == null || w == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("불러오는 중…", color = p.muted) }
            return@Scaffold
        }
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") {
                HomeScreen(
                    r, w,
                    onLifts = { nav.goTab("lifts") }, onLog = { nav.goTab("log") },
                    onNewWorkout = { nav.navigate("editor") }, onOpenWorkout = { nav.navigate("editor?id=$it") },
                )
            }
            composable("lifts") { LiftsScreen(vm, r, w, addRecord) }
            composable("log") {
                LogScreen(w, onOpen = { nav.navigate("editor?id=$it") }, onNew = { d -> nav.navigate(if (d != null) "editor?date=$d" else "editor") })
            }
            composable("settings") { SettingsScreen(vm, theme, onTheme, r.size to w.size) }
            composable(
                "editor?id={id}&date={date}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("date") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { e ->
                val id = e.arguments?.getLong("id")?.takeIf { it > 0 }
                EditorScreen(vm, id, e.arguments?.getString("date"), r, w) { nav.popBackStack() }
            }
        }
    }
}
