# 🏂 SnowTrack – Sí- és Snowboard Telemetria & Barátkövető

Modern, natív Android alkalmazás síeléshez és snowboardozáshoz: valós idejű sebesség- és szintkülönbség-méréssel, automatikus kör- és felvonó-felismeréssel, QR-kódos élő barátkövetéssel, valamint akciókamera-szinkronizációval.

---

## ✨ Főbb funkciók

* **🎯 Tűpontos GPS + Barométer telemetria:** Automatikusan szűri a hegyvidéki GPS-kiugrásokat, összeveti a koordinátákat a sebességgel, és a beépített légnyomásmérővel (vagy GPS-szűrővel) pontosan méri a szintkülönbséget és az esésszöget.
* **🎿 Okos Csúszás (RUN) és Felvonó (LIFT) felismerés:** Automatikusan szétválasztja a lesiklásokat, a felvonózást és a völgyállomási pihenőket – a pálya közepi megállásoknál (pl. társak bevárásánál) nem vágja ketté a kört.
* **🗺️ Interaktív Sítérkép (OpenStreetMap & OpenSkiMap):** Bármely síterep pályái és felvonói letölthetők előre Wi-Fi-n, így offline, mobilnet nélkül is működik a hegyen.
* **👥 Élő Barátkövetés QR-kóddal:** Regisztráció és fiók nélkül, egyetlen QR-kód beolvasásával láthatjátok egymás élő pozícióját, sebességét és napi csúcssebességét a térképen.
* **🎥 Akciókamera vezérlés & GPX-Videó szinkron:** Wi-Fi-s vezérlés **GitUp Git2P / G3 Duo** (Novatek) kamerákhoz (felvétel indítás/leállítás, fotó, óraszinkron), valamint a felvett MP4 videók automatikus összepárosítása a GPX-telemetriával.
* **🔄 Beépített automatikus frissítés:** Az alkalmazás induláskor automatikusan ellenőrzi a legújabb GitHub kiadásokat, és egyetlen koppintással frissíti magát.

---

## 📱 Ajánlott beállítások a pályán

1. **Helymeghatározás:** *Mindig engedélyezve* (Pontos helymeghatározás bekapcsolva).
2. **Akkumulátor-használat:** *Korlátlan (Nincs korlátozás)*, hogy lezárt képernyővel, kabátzsebben is folyamatosan mérjen.
3. **Térkép előtöltése:** Indulás előtt Wi-Fi-n nyisd meg a **Terep** fület, keresd le a síterepet, és nagyíts bele a térképbe.

---

## 🛠️ Technológiák

* **Android (Kotlin + Jetpack Compose, Material 3)**
* **Room (SQLite)** helyi adatbázis és GPX 1.1 export/import
* **OSMDroid** térképmotor + Overpass API pályaadatok
* **GitHub Actions** automatikus CI/CD APK fordítás és kiadás

