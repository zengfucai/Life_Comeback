package com.lifecomeback.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lifecomeback.app.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LifeComebackTheme {
                val vm: GameViewModel = viewModel()
                RootScreen(vm)
            }
        }
    }
}

@Composable
fun RootScreen(vm: GameViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(ui.message) {
        val msg = ui.message
        if (!msg.isNullOrBlank()) {
            snackbar.showSnackbar(msg)
            vm.clearMessage()
        }
    }

    Box(Modifier.fillMaxSize().background(Cream)) {
        if (ui.token == null) AuthScreen(vm) else MainScreen(vm, ui)
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp, start = 12.dp, end = 12.dp)
        ) { data ->
            androidx.compose.material3.Snackbar(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                containerColor = Ink,
                contentColor = Color.White
            ) {
                Text(data.visuals.message, color = Color.White, fontSize = 14.sp)
            }
        }
        if (ui.loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).height(3.dp),
                color = Gold,
                trackColor = Color.Transparent
            )
        }
    }
}

private data class TabItem(val title: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: GameViewModel, ui: UiState) {
    val tabs = listOf(
        TabItem("我的", Icons.Default.Person),
        TabItem("商业", Icons.Default.Business),
        TabItem("房产", Icons.Default.Home),
        TabItem("赌场", Icons.Default.Casino),
        TabItem("世界", Icons.Default.Public)
    )
    var tab by remember { mutableStateOf(0) }
    val me = ui.me
    val world = ui.world
    // 主界面顶部为深色导航栏：状态栏图标保持浅色
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val w = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = false
    }

    Scaffold(
        containerColor = Cream,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Ink,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = {
                    Column {
                        Text("Life Comeback", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        val sub = if (world != null) {
                            "第${world.gameDay}日 · ${world.gameDate}"
                        } else if (me != null) {
                            "第${me.gameDay}日 · ${me.gameDate}"
                        } else "多人在线社会经济模拟"
                        Text(sub, fontSize = 11.sp, color = GoldSoft)
                    }
                },
                actions = {
                    if (me != null) {
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
                            Text(money(me.balance), color = GoldSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("生命 ${me.health}", color = Color.White, fontSize = 10.sp)
                        }
                    }
                    IconButton(onClick = { vm.logout() }) {
                        Icon(Icons.Default.Logout, contentDescription = "退出")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Paper, tonalElevation = 4.dp) {
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = {
                            tab = index
                            if (index == 1) vm.refreshCompanies()
                            if (index == 2) vm.refreshProperties()
                            if (index == 0) vm.refreshMe()
                        },
                        icon = { Icon(item.icon, contentDescription = item.title) },
                        label = { Text(item.title, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Ink,
                            selectedTextColor = Ink,
                            indicatorColor = GoldSoft,
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                0 -> MeScreen(vm, ui)
                1 -> BusinessScreen(vm, ui)
                2 -> PropertyScreen(vm, ui)
                3 -> CasinoScreen(vm, ui)
                else -> WorldScreen(vm, ui)
            }
        }
    }
}