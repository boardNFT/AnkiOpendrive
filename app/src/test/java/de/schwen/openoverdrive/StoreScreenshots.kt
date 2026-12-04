package de.schwen.openoverdrive

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.schwen.openoverdrive.fleet.BatteryHistory
import de.schwen.openoverdrive.fleet.BatteryRecord
import de.schwen.openoverdrive.fleet.BatteryVerdict
import de.schwen.openoverdrive.fleet.CarProfile
import de.schwen.openoverdrive.fleet.CarProfiles
import de.schwen.openoverdrive.fleet.Fleet
import de.schwen.openoverdrive.fleet.LinkStatus
import de.schwen.openoverdrive.fleet.Settings
import de.schwen.openoverdrive.fleet.Upgrade
import de.schwen.openoverdrive.ui.screens.CarDetailScreen
import de.schwen.openoverdrive.ui.screens.GarageScreen
import de.schwen.openoverdrive.ui.screens.HomeScreen
import de.schwen.openoverdrive.ui.screens.WorkshopScreen
import de.schwen.openoverdrive.ui.theme.OpendriveTheme
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the main screens with a showcase fleet and saves them as PNG to app/build/screenshots.
 * Used for the README pictures, not as a regression test.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xhdpi")
class StoreScreenshots {
    private val thermo = "E1:0A:10:00:00:01"
    private val nuke = "E1:0A:11:00:00:02"
    private val ghost = "E1:0A:20:00:00:03"
    private val bigbang = "E1:0A:14:00:00:04"
    private val skull = "E1:0A:09:00:00:05"
    private val guardian = "E1:0A:12:00:00:06"

    @Before
    fun fleet() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        Fleet.init(app)
        Settings.update { it.copy(showGuide = false, language = Lang.Mode.EN) }
        val now = System.currentTimeMillis()
        val log = (0 until 60).map { i -> now - (60 - i) * 2000L to (3990 - i / 3 - if (i in 25..45) 140 else 0) }
        fun car(a: String, model: Int, link: LinkStatus, pct: Int?, rssi: Int, mv: Int? = null) = Fleet.patchSim(a) {
            it.copy(
                modelId = model, link = link, batteryPct = pct, rssi = rssi, firmware = 0x3069, lastSeenMs = now,
                onCharger = false, onTrack = true, batteryMv = mv, batteryLog = if (mv != null) log else emptyList(),
                connectAttempts = 3, lastConnectMs = now - 240_000,
            )
        }
        car(thermo, 10, LinkStatus.READY, 92, -52, 3972)
        car(nuke, 11, LinkStatus.READY, 78, -60)
        car(ghost, 20, LinkStatus.READY, 64, -66)
        car(bigbang, 14, LinkStatus.IDLE, null, -71)
        car(skull, 9, LinkStatus.IDLE, null, -80)
        car(guardian, 12, LinkStatus.CONNECTING, null, -74)

        CarProfiles.seed(thermo, CarProfile(
            xp = 1620, laps = 214, distanceCm = 4_830_000, races = 23, wins = 9, podiums = 17, battles = 12, kos = 31,
            bestLapMs = 6420, upgrades = mapOf(Upgrade.SPEED to 2, Upgrade.ACCEL to 1, Upgrade.ARMOR to 2), firstSeenMs = now - 2 * 86_400_000L,
        ))
        CarProfiles.seed(nuke, CarProfile(xp = 640, laps = 80, races = 8, wins = 2))
        CarProfiles.seed(ghost, CarProfile(xp = 260, laps = 22))
        BatteryHistory.clear(thermo)
        BatteryHistory.add(thermo, BatteryRecord(now - 3_600_000, "load", BatteryVerdict.GOOD.name, restMv = 3990, loadAvgMv = 3850, loadMinMv = 3810, recoverMv = 3975))
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        // Plain activity + software draw. The compose test rule waits for "idle", which never
        // comes because the backdrop, radar and battery poll keep running.
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.setContent { OpendriveTheme { content() } }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1500))
        val root = activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val dir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        controller.pause().stop().destroy()
    }

    @Test fun home() = shot("1_home") { HomeScreen("1.5.0") {} }

    @Test fun garage() = shot("2_garage") { GarageScreen(onBack = {}, onDrive = {}) }

    @Test fun carDetail() = shot("3_car") { CarDetailScreen(thermo, onBack = {}, onWorkshop = {}) }

    @Test fun workshop() = shot("4_workshop") { WorkshopScreen(onBack = {}, initialCar = thermo) }

    @Test fun noCars() {
        Fleet.removeDemoCars()
        listOf(thermo, nuke, ghost, bigbang, skull, guardian).forEach { a -> Fleet.patchSim(a) { it.copy(link = LinkStatus.IDLE) } }
        shot("5_home_empty") { HomeScreen("1.5.0") {} }
    }
}
