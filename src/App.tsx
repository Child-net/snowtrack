import { useMemo, useState } from "react";
import files from "./generated/projectFiles.json";
import { projectZipBase64 } from "./generated/projectZip";

type ProjectFile = { path: string; content: string };
const projectFiles = files as ProjectFile[];

function downloadZip() {
  const bin = atob(projectZipBase64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  const blob = new Blob([bytes], { type: "application/zip" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = "snowtrack-android.zip";
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}

const tabs = [
  {
    icon: "🗺️",
    title: "Térkép, Élő Mérés & Kamera",
    items: [
      "ForegroundService: FusedLocation + barométer, lezárt képernyővel is mér",
      "Csúszás / Felvonó / Pihenő automatikus szétválogatás, Room mentés",
      "Highlight időbélyegek: csúcssebesség, ugrások, esések",
      "GPX export / import (highlightok <wpt>-ként)",
      "OSMdroid térkép, barátok élő pozíciója",
      "GitUp Git2P Wi-Fi vezérlő (192.168.1.254), Auto-Record csúszáskor",
    ],
  },
  {
    icon: "🏔️",
    title: "Terepkereső & Hójelentés",
    items: [
      "Nominatim keresés (pl. Ždiar Strachan)",
      "Overpass: pályák kék/piros/fekete, felvonók szaggatott vonallal",
      "Offline Room-cache a letöltött terepekhez",
      "Open-Meteo: hőmérséklet, szél, hóvastagság, 24 órás havazás",
    ],
  },
  {
    icon: "👥",
    title: "QR-barátok, Párbaj & SOS",
    items: [
      "Automatikus helyi UUID, csak becenevet kér – nincs login",
      "Saját QR (ZXing) + QR-olvasó (CameraX + ML Kit)",
      "FriendSyncRepository: Firebase RTDB vagy Demo (2 szimulált barát)",
      "Én vs. Barát statisztika + ranglista",
      "1-gombos SOS: koordináta, magasság, akku → vágólap + megosztás",
    ],
  },
  {
    icon: "📈",
    title: "Statisztika & GPX Videó",
    items: [
      "Sebesség- és magasságprofil, csúszásonkénti meredekség (fok)",
      "Szezon összesítő, Hideg idő / Akkukímélő mód",
      "Videó + GPX telemetria lejátszó: élő sebesség és magasság a videón",
      "Időszinkron-finomhangolás, ugrás a highlightokra",
    ],
  },
];

function FileBrowser() {
  const [selected, setSelected] = useState("app/src/main/java/com/snowtrack/app/tracking/TrackingEngine.kt");
  const [query, setQuery] = useState("");
  const [copied, setCopied] = useState(false);

  const filtered = useMemo(
    () => projectFiles.filter((f) => f.path.toLowerCase().includes(query.toLowerCase())),
    [query]
  );
  const current = projectFiles.find((f) => f.path === selected) ?? projectFiles[0];
  const lines = current.content.split("\n").length;

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(current.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      setCopied(false);
    }
  };

  return (
    <div className="grid gap-4 lg:grid-cols-[320px_1fr]">
      <div className="rounded-2xl border border-white/10 bg-zinc-950 p-3">
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Fájl keresése…"
          className="mb-3 w-full rounded-xl border border-white/10 bg-black px-3 py-2 text-sm text-white outline-none placeholder:text-zinc-500 focus:border-sky-400"
        />
        <div className="max-h-[560px] space-y-0.5 overflow-auto pr-1">
          {filtered.map((f) => (
            <button
              key={f.path}
              onClick={() => setSelected(f.path)}
              className={`block w-full truncate rounded-lg px-2 py-1.5 text-left font-mono text-xs transition ${
                f.path === current.path ? "bg-sky-400 text-black" : "text-zinc-300 hover:bg-white/10"
              }`}
              title={f.path}
            >
              {f.path}
            </button>
          ))}
        </div>
      </div>
      <div className="min-w-0 rounded-2xl border border-white/10 bg-zinc-950">
        <div className="flex items-center justify-between gap-3 border-b border-white/10 px-4 py-3">
          <div className="min-w-0">
            <p className="truncate font-mono text-sm text-sky-300">{current.path}</p>
            <p className="text-xs text-zinc-500">{lines} sor</p>
          </div>
          <button
            onClick={copy}
            className="shrink-0 rounded-lg bg-white/10 px-3 py-1.5 text-xs font-semibold text-white hover:bg-white/20"
          >
            {copied ? "Másolva ✓" : "Másolás"}
          </button>
        </div>
        <pre className="max-h-[560px] overflow-auto p-4 font-mono text-xs leading-relaxed text-zinc-200">
          {current.content}
        </pre>
      </div>
    </div>
  );
}

export default function App() {
  const totalLines = useMemo(() => projectFiles.reduce((n, f) => n + f.content.split("\n").length, 0), []);
  const kotlinFiles = projectFiles.filter((f) => f.path.endsWith(".kt")).length;

  return (
    <div className="min-h-screen bg-black text-white">
      <header className="relative overflow-hidden border-b border-white/10">
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_top,rgba(79,195,247,0.25),transparent_60%)]" />
        <div className="relative mx-auto max-w-6xl px-5 py-16 sm:py-24">
          <p className="mb-4 inline-flex items-center gap-2 rounded-full border border-sky-400/40 bg-sky-400/10 px-3 py-1 text-xs font-semibold tracking-wide text-sky-300">
            ANDROID · KOTLIN · JETPACK COMPOSE
          </p>
          <h1 className="text-4xl font-black tracking-tight sm:text-6xl">
            SnowTrack <span className="text-sky-400">❄</span>
          </h1>
          <p className="mt-4 max-w-2xl text-lg text-zinc-300">
            Teljes, Android Studióban azonnal megnyitható snowboard/sí nyomkövető alkalmazás. AMOLED sötét,
            kesztyűbarát felület, 4 alsó fül, bejelentkezés nélkül – offline is elindul.
          </p>
          <div className="mt-8 flex flex-wrap items-center gap-3">
            <button
              onClick={downloadZip}
              className="rounded-2xl bg-sky-400 px-7 py-4 text-lg font-bold text-black shadow-lg shadow-sky-500/20 transition hover:bg-sky-300 active:scale-[0.98]"
            >
              ⬇ Projekt letöltése (.zip)
            </button>
            <a
              href="#forras"
              className="rounded-2xl border border-white/15 px-6 py-4 text-lg font-semibold text-white hover:bg-white/10"
            >
              Forráskód böngészése
            </a>
          </div>
          <dl className="mt-10 grid max-w-xl grid-cols-2 gap-4 sm:grid-cols-4">
            {[
              ["minSdk", "26"],
              ["targetSdk", "35"],
              ["Fájl", String(projectFiles.length)],
              ["Kotlin", `${kotlinFiles} fájl`],
            ].map(([k, v]) => (
              <div key={k} className="rounded-2xl border border-white/10 bg-zinc-950 p-3">
                <dt className="text-xs text-zinc-500">{k}</dt>
                <dd className="text-xl font-bold">{v}</dd>
              </div>
            ))}
          </dl>
        </div>
      </header>

      <main className="mx-auto max-w-6xl space-y-16 px-5 py-14">
        <section>
          <h2 className="mb-6 text-2xl font-bold">Fülek és funkciók</h2>
          <div className="grid gap-4 md:grid-cols-2">
            {tabs.map((t) => (
              <article key={t.title} className="rounded-3xl border border-white/10 bg-zinc-950 p-6">
                <h3 className="mb-3 text-xl font-bold">
                  <span className="mr-2">{t.icon}</span>
                  {t.title}
                </h3>
                <ul className="space-y-2 text-sm text-zinc-300">
                  {t.items.map((i) => (
                    <li key={i} className="flex gap-2">
                      <span className="text-sky-400">▸</span>
                      <span>{i}</span>
                    </li>
                  ))}
                </ul>
              </article>
            ))}
          </div>
        </section>

        <section className="grid gap-4 md:grid-cols-2">
          <div className="rounded-3xl border border-white/10 bg-zinc-950 p-6">
            <h2 className="mb-3 text-xl font-bold">Megnyitás és futtatás</h2>
            <ol className="list-decimal space-y-2 pl-5 text-sm text-zinc-300">
              <li>Csomagold ki a zip-et, majd Android Studio (Ladybug+, JDK 17) → <b>File ▸ Open</b> → <code className="text-sky-300">snowtrack-android</code>.</li>
              <li>Várd meg a Gradle sync-et (AGP 8.7.3, Kotlin 2.0.21, version catalog).</li>
              <li>Futtasd valódi telefonon: <b>Run ▸ app</b> (GPS és barométer miatt ajánlott).</li>
              <li>Parancssor: <code className="text-sky-300">./gradlew assembleDebug</code></li>
            </ol>
          </div>
          <div className="rounded-3xl border border-white/10 bg-zinc-950 p-6">
            <h2 className="mb-3 text-xl font-bold">Firebase vagy Demó mód</h2>
            <p className="text-sm text-zinc-300">
              Ha létezik az <code className="text-sky-300">app/google-services.json</code>, a
              <code className="mx-1 text-sky-300">FirebaseFriendSyncRepository</code> működik (15 mp, akkukímélő módban 30 mp).
              Ha nincs, a beépített <code className="mx-1 text-sky-300">DemoFriendSyncRepository</code> két szimulált
              baráttal – így hiba nélkül fordul és fut.
            </p>
          </div>
          <div className="rounded-3xl border border-white/10 bg-zinc-950 p-6 md:col-span-2">
            <h2 className="mb-3 text-xl font-bold">GitUp Git2P (Novatek NT96660) – Wi-Fi API</h2>
            <div className="grid gap-2 font-mono text-xs sm:grid-cols-2">
              {[
                ["START", "http://192.168.1.254/?custom=1&cmd=2001&par=1"],
                ["STOP", "http://192.168.1.254/?custom=1&cmd=2001&par=0"],
                ["Fotó", "http://192.168.1.254/?custom=1&cmd=1001"],
                ["Óraszinkron", "cmd=3005&str=YYYY-MM-DD  +  cmd=3006&str=HH:MM:SS"],
              ].map(([k, v]) => (
                <div key={k} className="rounded-xl bg-black p-3">
                  <span className="mr-2 font-sans text-sm font-bold text-sky-300">{k}</span>
                  <span className="break-all text-zinc-300">{v}</span>
                </div>
              ))}
            </div>
          </div>
        </section>

        <section id="forras">
          <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
            <h2 className="text-2xl font-bold">Forráskód</h2>
            <p className="text-sm text-zinc-500">
              {projectFiles.length} fájl · {totalLines.toLocaleString("hu-HU")} sor
            </p>
          </div>
          <FileBrowser />
        </section>
      </main>

      <footer className="border-t border-white/10 py-8 text-center text-xs text-zinc-500">
        SnowTrack – natív Android projekt · Kotlin · Jetpack Compose · Room · OSMdroid · CameraX · ML Kit
      </footer>
    </div>
  );
}
