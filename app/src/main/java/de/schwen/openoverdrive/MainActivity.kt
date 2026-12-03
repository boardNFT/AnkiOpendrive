package de.schwen.openoverdrive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.schwen.openoverdrive.fleet.Battle
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.Race
import de.schwen.openoverdrive.ui.screens.BattleScreen
import de.schwen.openoverdrive.ui.screens.CareerScreen
import de.schwen.openoverdrive.ui.screens.CarDetailScreen
import de.schwen.openoverdrive.ui.screens.DriveScreen
import de.schwen.openoverdrive.ui.screens.GarageScreen
import de.schwen.openoverdrive.ui.screens.HomeScreen
import de.schwen.openoverdrive.ui.screens.RaceScreen
import de.schwen.openoverdrive.ui.screens.SettingsScreen
import de.schwen.openoverdrive.ui.screens.TimeTrialScreen
import de.schwen.openoverdrive.ui.screens.TrackScreen
import de.schwen.openoverdrive.ui.screens.WorkshopScreen
import de.schwen.openoverdrive.ui.theme.OpendriveTheme
import feature.discovery.DiscoveryScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        Fleet.init(this)
        setContent {
            OpendriveTheme {
                AppNav()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Safety: when the app goes to the background, stop all cars.
        if (!isChangingConfigurations) {
            if (Race.state.value.phase == Race.Phase.RUNNING || Race.state.value.phase == Race.Phase.COUNTDOWN) Race.abort()
            if (Battle.state.value.phase == Battle.Phase.RUNNING || Battle.state.value.phase == Battle.Phase.COUNTDOWN) Battle.abort()
            if (de.schwen.openoverdrive.fleet.TrackScanner.state.value.phase != de.schwen.openoverdrive.fleet.TrackScanner.Phase.IDLE) {
                de.schwen.openoverdrive.fleet.TrackScanner.cancel()
            }
            Fleet.stopAll()
        }
    }
}

@Composable
fun AppNav(navController: NavHostController = rememberNavController()) {
    val ctx = LocalContext.current
    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    val back: () -> Unit = { navController.popBackStack() }
    NavHost(navController, startDestination = "home") {
        composable("home") { HomeScreen(versionName) { route -> navController.navigate(route) } }
        composable("garage") { GarageScreen(onBack = back, onDrive = { navController.navigate("drive") }, onOpenCar = { navController.navigate("car/$it") }) }
        composable("car/{address}") { e ->
            CarDetailScreen(e.arguments?.getString("address") ?: "", onBack = back, onWorkshop = { navController.navigate("workshop?car=$it") })
        }
        composable("drive") { DriveScreen(onBack = back, onGarage = { navController.navigate("garage") }) }
        composable("race") { RaceScreen(onBack = back, onGarage = { navController.navigate("garage") }) }
        composable("career") { CareerScreen(onBack = back, onGarage = { navController.navigate("garage") }) }
        composable("battle") { BattleScreen(onBack = back, onGarage = { navController.navigate("garage") }) }
        composable("track") { TrackScreen(onBack = back, onGarage = { navController.navigate("garage") }) }
        composable("trial") { TimeTrialScreen(onBack = back, onGarage = { navController.navigate("garage") }) }
        composable("settings") { SettingsScreen(onBack = back, versionName = versionName) }
        composable("workshop?car={car}", arguments = listOf(androidx.navigation.navArgument("car") { nullable = true; defaultValue = null })) { e -> WorkshopScreen(onBack = back, initialCar = e.arguments?.getString("car")) }
    }
}

/** The original OpenOverdrive screens, kept as "Werkstatt" for diagnostics. */
@Composable
fun LegacyNav(onExit: () -> Unit) {
    val nav = rememberNavController()
    val bleClient = remember { BleProvider.client }
    NavHost(nav, startDestination = "discovery") {
        composable("discovery") {
            DiscoveryScreen(
                onConnected = { address, name ->
                    val encoded = name?.let { java.net.URLEncoder.encode(it, "UTF-8") }
                    nav.navigate(if (encoded != null) "lobby/$address?name=$encoded" else "lobby/$address")
                },
                bleClient = bleClient,
                onOpenDiagnostics = { nav.navigate("diagnostics") }
            )
        }
        composable("drive_sp/{address}?name={name}") { e ->
            feature.drive.SinglePlayerDriveScreen(
                address = e.arguments?.getString("address") ?: "",
                displayName = e.arguments?.getString("name"),
                onBack = { nav.popBackStack() }, bleClient = bleClient
            )
        }
        composable("drive_mp/{address}?name={name}") { e ->
            feature.drive.MultiPlayerDriveScreen(
                address = e.arguments?.getString("address") ?: "",
                displayName = e.arguments?.getString("name"),
                onBack = { nav.popBackStack() }, bleClient = bleClient
            )
        }
        composable("diagnostics") { DiagnosticsScreen(onBack = { nav.popBackStack() }, bleClient = bleClient) }
        composable("lobby/{address}?name={name}") { e ->
            val address = e.arguments?.getString("address")
            val name = e.arguments?.getString("name")
            MultiplayerScreen(
                selectedAddress = address,
                selectedName = name,
                onBack = { nav.popBackStack() },
                onStartDrive = { addr, nm, isMultiplayer ->
                    val a = addr ?: address
                    val n = nm ?: name
                    if (!a.isNullOrBlank()) {
                        val encoded = n?.let { java.net.URLEncoder.encode(it, "UTF-8") }
                        val base = if (isMultiplayer) "drive_mp" else "drive_sp"
                        nav.navigate(if (encoded != null) "$base/$a?name=$encoded" else "$base/$a")
                    }
                }
            )
        }
    }
    androidx.activity.compose.BackHandler(enabled = nav.previousBackStackEntry == null) { onExit() }
}
