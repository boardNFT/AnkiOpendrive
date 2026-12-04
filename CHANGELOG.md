# Changelog

Versions of the AnkiOpendrive app. Every version is published as release `vX.Y.Z` with the file `AnkiOpendrive-X.Y.Z.apk`.
The version number lives in `app/build.gradle.kts` (`versionName`) and goes up with every new test version.

## 1.5.0
- **English version:** The whole app is now available in English and German. Phones set to Germany, Austria or Switzerland get German, all other countries get English.
- **Language setting:** Choose Automatic, Deutsch or English in the settings.
- README and changelog on GitHub are now in English.

## 1.4.1
- **No cars connected:** Home, Drive, Race, Battle and Time trial now show the pink Ghost car with a hint and a button to the garage.
- Shorter subtitles on the home screen so nothing gets cut off.
- App screenshots in the README. They are rendered automatically during the build.

## 1.4.0
- **Real car pictures:** All 19 Overdrive models now have pictures based on photos of real cars, in the same reduced neon style. Unknown models keep the drawn graphic.
- **Car detail page:** Tap a car in the garage to see its picture, nickname (renamable), level with XP bar, upgrades, stats (laps, distance, best lap, races, wins, battles, KOs) and the battery state from the workshop. From there you can open the workshop with that car.
- **Levels and upgrades per car:** Every car earns its own XP (laps, race places, battles, KOs) and levels up to 20. Each level gives one point for speed, acceleration, energy (weapons recharge faster) or armor (less damage). Points can be reassigned at any time.
- The garage shows each car's level. A pink dot means there are upgrade points to spend.

## 1.3.0
- **Cars look more like the real ones:** Every Overdrive model has its own shape (supercar, muscle car, armored car, truck, semi) and its typical colors and patterns, e.g. Thermo with flames, Nuke with warning stripes, Big Bang in camo, x52 in two tones. The reduced neon style stays.
- **Runtime test** in the workshop: the car drives at an easy pace until the battery is empty and the app measures how long it lasts. The result goes into the history.
- **Firmware:** The workshop shows the firmware version and explains how to update.
- **Battery care:** Tips on what really helps the batteries and what harms them.

## 1.2.0
- **Load test only off the charger:** If the car is on the charger, the test is blocked and the app tells you to take it off. On the charger the display now says "charging voltage" instead of a battery verdict.
- **Shutdown under load is detected:** If the connection drops during the test, the test ends right away with "Shuts off under load" and records after how many seconds it happened. If the car doesn't move at all, the app says so too.
- **New charger test (1 min):** Checks on the charger whether the car has charger contact and whether the voltage rises: "Charging", "Fully charged", "Not charging" or "No charger contact".
- **History per car:** All tests and every dropped connection are saved permanently, across reconnects and app restarts. The workshop sums them up in an overall verdict (e.g. "3 tests, switched off 2×, lasts avg 7 s"). The verdict also shows in the car picker.
- The test result stays visible even if the car disconnected during the test.

## 1.1.0
- **New workshop** (replaces the old classic mode): pick a connected car and check everything on one screen. Spin the wheels (slider and slow/medium/fast), lane left/right, U-turn, stop, light color, headlights and flashing.
- **Battery analysis:** Live voltage with a chart. New load test (30 s): measures at rest, while driving and afterwards, and tells you whether the battery is OK, weak, worn out or empty.
- **Connection diagnosis:** Signal strength, attempts, failures, drops and the last error in plain words. Battery and charger state from the radio signal, even if the car won't connect. Plus tips for cars that don't show up.
- Garage: connect/disconnect are now small round buttons and no longer cover the battery display.
- Demo cars have a simulated battery. Thermo has a weak battery on purpose so you can try the test.

## 1.0.0
- **First steps:** A short four-step guide on the home screen explains how to get started. Hide it with "Got it", turn it back on in the settings.
- Settings: delete records and reset the career. Shows the career stars collected.
- README with an overview of all modes.

## 0.9.0
- **Career mode:** New menu item "Career" with three leagues (Garage League, Neon Cup, Midnight Series), each with its own rival (Funke, Vex, Nox). Nine missions against AI cars that keep getting harder.
- Up to three stars per mission: goal reached, win, win with a lead of at least 2 seconds. Every completed mission unlocks the next. Progress is saved.
- A briefing before each mission with the rival's line, the goals and your car choice. Fully playable with demo mode, without real cars.

## 0.8.0
- **Demo mode:** Add three virtual cars (Skull, Groundshock, Thermo) in the garage. They drive on a virtual oval and work in every mode: drive, track scan, race, battle, time trial. Ideal for trying things out without a track.
- Fixed: after "Brake" or "Stop all", old throttle commands still waiting could speed the car up again. Brake commands now clear the queue.
- Fixed: brake commands and normal commands could overlap on the Bluetooth connection.
- When the app goes to the background, running races, battles and scans are stopped cleanly.

## 0.7.0
- **Sound effects** (generated entirely in code): start beeps and start signal, lap gong, record fanfare, a sound for each weapon, hits and KOs, connection tone. Can be turned off in the settings.
- Connecting is more robust: a failed first attempt (common on Samsung) is retried automatically.
- The app stays in portrait mode so the controls don't shift.

## 0.6.0
- **Time trial:** Live lap clock, gap to the record in green/red, last and best lap. Records are saved per car and track; on a new record the car flashes gold.
- **Settings:** Top speed (e.g. for kids), spring-back throttle (let go = brake), tilt steering (tilt the phone = lane change), vibration.
- Fixed: in races the throttle sometimes didn't react after the countdown.

## 0.5.0
- **Battle mode** with our own arsenal: Pulse, Railgun, EMP, Shield and Turbo. Energy recharges continuously, every weapon has a cooldown.
- Hits are felt on the track: the car that is hit flashes red and slows down briefly. On a KO it stops and comes back after 4 seconds.
- AI fighters shoot, shield themselves and fire the turbo depending on their level.
- Health and energy bars, KO counter, battle ticker, the phone vibrates on hits, winner screen.
- With a scanned track you only hit cars that are really ahead of you.
- AI drivers for race and battle now share one driving logic.

## 0.4.0
- **Race mode:** Starting grid with any number of cars, 1 to 20 laps.
- Every car is either **you** or an **AI driver** in four levels (Rookie, Pro, Ace, Legend). The AI varies its pace, brakes in curves, changes lanes and keeps the race exciting.
- **Start lights on the cars:** The lights count down red, red, yellow, green, plus big start lights on the phone.
- Live standings with laps, last and best lap time, live map (if scanned).
- **Podium** with gold, silver, bronze, total times and a rematch button. The winner flashes gold.

## 0.3.0
- **Track scan:** A car drives one slow lap, recognizes every piece (straight, curve left/right, start) and draws a map from it. The track is saved.
- **Live map:** Neon race track with start/finish flag; all connected cars move along as glowing dots.
- Lap counting in the background for all cars (the base for race mode).

## 0.2.0
- Completely new design: dark neon racing look, animated logo, new app icon, the app is now called "OpenDrive".
- Home screen with game mode tiles.
- New garage: finds all cars and trucks, shows model, color, signal and battery; "Connect all".
- New connection layer for **several cars at once**: every connection runs on its own, commands are sent cleanly one after another, automatic reconnect when a connection drops.
- New drive screen: big throttle, speedometer, lane display, lane change, brake, U-turn, light color and headlights, switching between connected cars.
- Safety: cars stop when the app goes to the background.
- The old screens stay reachable under "Workshop".
- Fixed: model names of Corax, Hadion, Spektrix and Ghost.

## 0.1.1
- APK files and releases now carry the version number.

## 0.1.0
- First automatic build of OpenOverdrive (search, connect, speed, lane change, lights, battery, diagnostics).
