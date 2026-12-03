package de.schwen.openoverdrive

import android.app.Application
import core.ble.AndroidBleClient

class OpenOverdriveApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BleProvider.init(this)
        de.schwen.openoverdrive.fleet.Fleet.init(this)
        de.schwen.openoverdrive.fleet.TrackStore.init(this)
        de.schwen.openoverdrive.fleet.Settings.init(this)
        de.schwen.openoverdrive.fleet.Records.init(this)
        de.schwen.openoverdrive.fleet.Career.init(this)
        de.schwen.openoverdrive.fleet.BatteryHistory.init(this)
        de.schwen.openoverdrive.fleet.CarProfiles.init(this)
        de.schwen.openoverdrive.fleet.TrackTracker.start()
    }
}
