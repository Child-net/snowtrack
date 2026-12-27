# SnowTrack – snowboard / sí nyomkövető (Android, Kotlin + Jetpack Compose)

Natív Android alkalmazás, AMOLED sötét, kesztyűbarát felülettel és 4 alsó navigációs füllel.
**Nincs bejelentkezés / regisztráció**: az első indításkor a háttérben létrejön egy helyi UUID, az app csak egy becenevet kér, majd azonnal megnyílik a főképernyő (offline is 100%-ban elindul).

## Megnyitás és fordítás

1. Android Studio (Ladybug 2024.2.1 vagy újabb), JDK 17.
2. `File ▸ Open` → válaszd a `snowtrack-android` mappát.
3. Gradle sync után `Run ▸ app`.

Parancssorból: `./gradlew assembleDebug`

* `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`
* Gradle Kotlin DSL + version catalog (`gradle/libs.versions.toml`)

## Fülek

| Fül | Tartalom |
| --- | --- |
| **Térkép** | OSMdroid térkép (Mapnik / OpenTopo), élő mérés HUD, START/STOP, barátok élő pozíciója, pályák és felvonók, összecsukható **GitUp Git2P** kameravezérlő |
| **Terep** | Nominatim keresés, Overpass pályák (kék/piros/fekete, felvonók szaggatott vonallal), offline Room-cache, Open-Meteo hójelentés |
| **Barátok** | QR-profil (ZXing), QR-olvasó (CameraX + ML Kit), Room barátlista, élő helymegosztás kapcsoló, **Én vs. Barát** párbaj + ranglista, **1-gombos SOS** |
| **Statisztika** | Napi sebesség-/magasságprofil, csúszásonkénti bontás (meredekség fokban), highlightok, szezon összesítő, GPX export/import, Hideg idő / Akkukímélő mód, **videó + GPX telemetria lejátszó** |

## Háttérmérés

`TrackingService` (ForegroundService, `foregroundServiceType="location"`):

* `FusedLocationProviderClient` (1 mp, akkukímélő módban 3 mp)
* `Sensor.TYPE_PRESSURE` barométer – a GPS-sel folyamatosan kalibrált, fúzionált magasság
* `TrackingEngine` – tiszta Kotlin logika, amely **Csúszás (RUN) / Felvonó (LIFT) / Pihenő (IDLE)** szakaszokra bontja a mérést (késleltetett váltás, visszamenőleges szegmenshatárral)
* Room: `sessions`, `track_points`, `segments`, `highlights`, `friends`, `resort_cache`
* **Highlight időbélyegek**: csúcssebesség (új napi rekord), ugrások (gyorsulásmérő szabadesés ≥ 0,4 s) és esések (erős becsapódás + hirtelen megállás). Csak csúszás közben aktív a gyorsulásmérő.
* A highlightok bekerülnek a GPX exportba `<wpt>` elemként is.

## GitUp Git2P (Novatek NT96660) – Wi-Fi API

Cím: `http://192.168.1.254/` (`usesCleartextTraffic="true"`).

| Funkció | Kérés |
| --- | --- |
| Felvétel START | `/?custom=1&cmd=2001&par=1` |
| Felvétel STOP | `/?custom=1&cmd=2001&par=0` |
| Fotó | `/?custom=1&cmd=1001` |
| Óraszinkron | `/?custom=1&cmd=3005&str=YYYY-MM-DD` + `/?custom=1&cmd=3006&str=HH:MM:SS` |

A kérések kifejezetten a Wi-Fi hálózaton mennek (internet nélküli kamera-AP esetén is). Ha nincs kamera, a kártya csak halványan jelzi: „Nincs csatlakoztatva” – hibaüzenet nélkül. **Auto-Record csúszáskor**: a szolgáltatás magától indítja/leállítja a felvételt.

## Barátrendszer és Firebase

QR-tartalom: `snowtrack://friend?id=<UUID>&n=<becenév>`. Egyszeri beolvasás után a barát a Room adatbázisban marad.

`FriendSyncRepository` interfész:

* **`app/google-services.json` létezik** → `FirebaseFriendSyncRepository` (Realtime Database, `/users/{uuid}`), 15 mp-es szinkron (akkukímélő módban 30 mp).
* **nincs `google-services.json`** → `DemoFriendSyncRepository` (2 szimulált barát), hibamentesen fordul.

Firebase bekapcsolása: hozz létre egy Firebase projektet `com.snowtrack.app` csomagnévvel, engedélyezd a Realtime Database-t, majd másold a `google-services.json` fájlt az `app/` mappába, és szinkronizálj. Fejlesztői szabályok (példa):

```json
{ "rules": { "users": { "$uid": { ".read": true, ".write": true } } } }
```

(Éles használathoz szigorítsd – pl. Firebase anonymous auth + szabályok.)

## SOS

Egy nagy piros gomb: kiolvassa az aktuális GPS-koordinátát, a tengerszint feletti magasságot és az akkuszintet, vágólapra másolja, és azonnal megnyitja az Android megosztás menüt előre megírt szöveggel és kattintható Google Maps linkkel.

## Mappaszerkezet

```
snowtrack-android/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradle/libs.versions.toml, gradle/wrapper/…
└── app/
    ├── build.gradle.kts, proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/ (téma, ikon, FileProvider útvonalak)
        └── java/com/snowtrack/app/
            ├── SnowTrackApp.kt, MainActivity.kt
            ├── data/ (Prefs, db/Entities, Daos, AppDatabase)
            ├── model/Models.kt
            ├── tracking/ (TrackingService, TrackingEngine, ImpactDetector, TrackingState)
            ├── camera/GitUpCameraController.kt
            ├── gpx/GpxManager.kt
            ├── net/ (Http, ResortRepository, WeatherRepository)
            ├── social/ (FriendSyncRepository, FriendSyncManager, FriendLink, SosManager)
            ├── util/Utils.kt
            └── ui/ (AppRoot, MapScreen, ResortScreen, FriendsScreen, DuelScreen,
                     QrScanner, StatsScreen, VideoTab, CameraCard, Components, theme/)
```

## Engedélyek

Helyadat (pontos), értesítések (Android 13+), kamera (QR-olvasó). A mérés a képernyő lezárásakor is fut (előtér-szolgáltatás + részleges WakeLock). Android beállításokban az akkuoptimalizálásból érdemes kivenni az appot.
