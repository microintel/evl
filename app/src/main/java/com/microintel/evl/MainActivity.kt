package com.microintel.evl

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.microintel.evl.data.EvlDb
import com.microintel.evl.data.Dictionary
import com.microintel.evl.data.Fx
import com.microintel.evl.data.Net
import com.microintel.evl.data.Rewards
import com.microintel.evl.data.Store
import com.microintel.evl.data.Words
import com.microintel.evl.screens.*
import com.microintel.evl.ui.*
import com.microintel.evl.util.Speech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        Speech.init(this)
        Net.watch(this)
        setContent {
            EvlTheme(Store.settings.theme) {
                val dark = C.dark
                val view = LocalView.current
                SideEffect {
                    val ctl = WindowCompat.getInsetsController(window, view)
                    ctl.isAppearanceLightStatusBars = !dark
                    ctl.isAppearanceLightNavigationBars = !dark
                }
                Root()
            }
        }
    }
}

@Composable
private fun Root() {
    val ctx = LocalContext.current
    var boot by remember { mutableStateOf("loading") }       // loading | ready | error
    var err by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    var splashDone by rememberSaveable { mutableStateOf(false) }
    val systemDark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    LaunchedEffect(attempt) {
        boot = "loading"
        try {
            withContext(Dispatchers.IO) {
                val db = EvlDb(ctx.applicationContext)
                Words.load(ctx.applicationContext)
                Store.init(db, systemDark)
                Dictionary.init()
            }
            Rewards.init()
            boot = "ready"
        } catch (e: Exception) { err = e.message ?: e.toString(); boot = "error" }
    }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        when {
            boot == "error" -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
                StateView("error", "Failed to load", "Retry") { attempt++ }
                Muted(err, 12, Modifier.padding(16.dp))
            }
            boot == "ready" && splashDone -> { AppShell(); FxHost() }
            else -> Splash { splashDone = true }      // stays until the animation ends and data is loaded
        }
    }
}

private val TABS = listOf(
    Triple("home", "Home", Pair(Ic.home, Ic.homeFill)),
    Triple("lists", "Lists", Pair(Ic.lists, Ic.listsFill)),
    Triple("reels", "Reels", Pair(Ic.reels, Ic.reelsFill)),
    Triple("tools", "Tools", Pair(Ic.tools, Ic.toolsFill)),
    Triple("progress", "Progress", Pair(Ic.chart, Ic.chartFill))
)

private fun activeTab(route: String): String = when {
    route.startsWith("study/review") || route == "review" || route == "worksheet" -> "tools"
    route.startsWith("test") || route == "blitz" -> "tools"
    route.startsWith("cat") -> "tools"
    route.startsWith("reels") -> "reels"
    route.startsWith("list") || route.startsWith("study") -> "lists"
    else -> route
}

@Composable
private fun AppShell() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val immersive = route.startsWith("study/") || route == "blitz" || route.startsWith("reelsplay") || route.startsWith("reelslist") || route.startsWith("catreels") || route.startsWith("catquiz")
    val tab = activeTab(route)

    // warn once if the database cannot be written
    LaunchedEffect(Store.saveErrors) { if (Store.saveErrors > 0) Toasts.show("Not saved", "error") }
    LaunchedEffect(Unit) { if (!Store.persistent) Toasts.show("Not saved", "error") }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // swipe left / right on a main tab to move to the next / previous one
            val goTab: (String) -> Unit = { r ->
                if (r == "home") nav.popBackStack("home", false)
                else nav.navigate(r) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true }
            }
            val swipe = Modifier.pointerInput(route) {
                val at = TABS.indexOfFirst { it.first == route }
                if (at < 0) return@pointerInput            // not a main tab (list, quiz, reels player...)
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = {
                        if (abs(dx) > 72.dp.toPx()) TABS.getOrNull(if (dx < 0) at + 1 else at - 1)?.let { goTab(it.first) }
                    }
                ) { _, amount -> dx += amount }
            }
            Box(Modifier.weight(1f).then(swipe)) {
                NavHost(nav, startDestination = "home") {
                    composable("home") { HomeScreen(nav) }
                    composable("lists") { ListsScreen(nav) }
                    composable("list/{id}", listOf(navArgument("id") { type = NavType.IntType })) { ListScreen(nav, it.arguments!!.getInt("id")) }
                    composable("review") { ReviewScreen(nav) }
                    composable("tools") { ToolsScreen(nav) }
                    composable("test") { TestHomeScreen(nav) }
                    composable("test/run/{day}", listOf(navArgument("day") { type = NavType.IntType })) { TestRunScreen(nav, it.arguments!!.getInt("day")) }
                    composable("worksheet") { WorksheetScreen(nav) }
                    composable("categories") { CategoriesScreen(nav) }
                    composable("catquiz?location={location}") { CategoryQuizScreen(nav, it.arguments?.getString("location").orEmpty()) }
                    composable("catreels?location={location}") { CategoryReelsScreen(nav, it.arguments?.getString("location").orEmpty()) }
                    composable("category/{location}?name={name}") {
                        CategoryScreen(nav, it.arguments?.getString("location").orEmpty(), it.arguments?.getString("name").orEmpty())
                    }
                    composable("blitz") { BlitzScreen(nav) }
                    composable("reels") { ReelsSetupScreen(nav) }
                    composable(
                        "reelsplay/{pd}/{from}/{to}/{mode}/{start}",
                        listOf(
                            navArgument("pd") { type = NavType.IntType }, navArgument("from") { type = NavType.IntType },
                            navArgument("to") { type = NavType.IntType }, navArgument("mode") { type = NavType.StringType },
                            navArgument("start") { type = NavType.IntType }
                        )
                    ) {
                        val a = it.arguments!!
                        ReelsPlayScreen(nav, a.getInt("pd"), a.getInt("from"), a.getInt("to"), a.getString("mode") == "serial", a.getInt("start"))
                    }
                    composable("reelslist/{id}", listOf(navArgument("id") { type = NavType.IntType })) {
                        ReelsPlayScreen(nav, 1, 1, 1, true, -1, it.arguments!!.getInt("id"))
                    }
                    composable("progress") { ProgressScreen(nav) }
                    composable("study/{list}/{mode}") { StudyScreen(nav, it.arguments!!.getString("list")!!, it.arguments!!.getString("mode")!!) }
                }
            }
            if (!immersive) TabBar(tab, goTab)
        }
        FamilyHost()
        ToastHost(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (immersive) 24.dp else 82.dp))
    }
}

@Composable
private fun TabBar(active: String, onTab: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(if (C.dark) androidx.compose.ui.graphics.Color.Black else C.surface)) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(58.dp)) {
            TABS.forEach { (route, label, icons) ->
                val on = route == active
                Column(
                    Modifier.weight(1f).fillMaxSize().tap { onTab(route) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Bi(if (on) icons.second else icons.first, 24.dp, if (on) C.accent else C.muted)
                    T(label, 11, bold = true, color = if (on) C.accent else C.muted, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}
