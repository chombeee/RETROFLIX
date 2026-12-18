# Design: App Frontend Retro ala ARTFLIX untuk Android TV

Tarikh: 2026-11-27 · Status: draf untuk semakan Faiz

## 1. Tujuan dan sebab

Faiz nak satu app **untuk guna sendiri** yang rasa macam console: UI macam Batocera dengan theme **Alekfull ARTFLIX**, jalan kat **Mi Box 3** (Android 9, 2GB RAM), dan juga kat mana-mana Android TV / Google TV.

App ni **frontend sahaja**. Dia papar library game dan lancarkan emulator yang dah dipasang. Emulasi dibuat oleh app emulator lain (Snes9x EX+, app .emu, DuckStation, PPSSPP dll.), sama macam cara Batocera / ES-DE berfungsi.

Keutamaan Faiz: **buka game laju dan main tak lag.** UI boleh berat sikit, asalkan tak ganggu game.

## 2. Matlamat

- UI ikut ARTFLIX (rujukan: video Batocera v38 + ARTFLIX yang Faiz kongsi):
  - **Skrin sistem:** gambar watak penuh skrin di latar. Kiri: nama sistem besar, "tahun | pembuat", penerangan pendek, butang `PLAY NOW` dan `N GAMES`. Kanan: senarai menegak logo sistem.
  - **Skrin game:** latar ialah fanart/screenshot game (video sebagai pilihan). Kiri: logo game, "tahun | developer", penerangan, `PLAY NOW` dan genre. Kanan: senarai menegak logo game (marquee/wheel).
  - Header `ARTFLIX` di atas, footer petunjuk butang dan jam di bawah.
- **Fokus statik:** item yang difokus **lebih besar** daripada yang lain (lebih kurang 1.3×), **tanpa animasi gerak**: tak ada teks bergulung (marquee), tak ada goyang/denyut. Tukar saiz serta-merta.
- **Baca game dari pendrive atau storage dalaman**, dipilih dalam Setting dan diingat.
- **Baca hasil Skraper** (format Batocera/EmulationStation): `gamelist.xml` + folder media.
- **Lancar game** ke emulator ikut sistem. Kosongkan memori dulu supaya game dapat RAM penuh.
- **Setting:** folder ROM, video latar on/off (asal: off), emulator ikut sistem.
- Kawalan penuh guna remote D-pad dan gamepad.

## 3. Bukan matlamat (v1)

- PS2 (Mi Box tak mampu; dibuang atas persetujuan Faiz).
- Emulasi dalam app (tiada core libretro dibawa).
- Scraper dalam app (Skraper di PC dulu; boleh ditambah kemudian).
- Enjin theme umum / semua 26 view ARTFLIX. Hanya satu susunan sistem + satu susunan game, dikod terus.
- Favorites, koleksi, carian, random. Footer hanya tunjuk butang yang benar-benar berfungsi.
- Edaran awam / Play Store (lesen ARTFLIX melarang guna komersial).

## 4. Anti-matlamat (gagal walaupun app "jalan")

- Ada jeda yang terasa antara tekan `A`/`PLAY NOW` dan emulator muncul.
- Frontend masih pegang banyak RAM (bitmap, video) semasa game dimainkan.
- Scroll tersekat atau terlepas input bila D-pad ditekan lama kat Mi Box.
- Teks atau logo bergerak/bergulung bila difokus.

## 5. Kekangan

- **Peranti minimum:** Mi Box 3 (Amlogic S905X, 2GB, Android 9). Mesti licin di sini.
- **minSdk 21** (Android 5.0), targetSdk terkini yang disokong toolchain Faiz. Mesti jalan di Google TV (Android 10–14).
- **Akses pendrive:** Android TV selalunya **tiada picker fail sistem (SAF/DocumentsUI)**, termasuk Mi Box. Jadi app guna **path fail terus** (`/storage/XXXX-XXXX/...`) dengan pelayar folder sendiri:
  - Android ≤ 10: `READ_EXTERNAL_STORAGE` (+ `requestLegacyExternalStorage`).
  - Android 11+: `MANAGE_EXTERNAL_STORAGE`. Sesetengah Google TV tiada skrin untuk benarkannya, jadi app tunjuk arahan ADB (`appops set <pkg> MANAGE_EXTERNAL_STORAGE allow`). Faiz memang biasa guna ADB.
  - Path fail terus juga paling serasi untuk emulator (kebanyakan terima path fail, bukan content URI).
- **Build:** Windows cmd ikut templat Faiz (JDK 17 Adoptium, `gradlew.bat ... --no-daemon`). Hasil akhir ialah **release APK** (`assembleRelease`) untuk kelajuan.
- **Lesen ARTFLIX:** guna peribadi sahaja. Artwork sistem dibundel untuk kegunaan Faiz, bukan untuk diedarkan.

## 6. Pendekatan yang dipertimbangkan

| Pendekatan | Kelebihan | Kekurangan |
|---|---|---|
| **A. App sendiri (Kotlin, TV) tiru layout ARTFLIX** ✅ dipilih | Kawal penuh kelajuan, memori dan cara lancar game; rupa paling hampir; ringan di Mi Box | Kena bina sendiri; hanya view terpilih |
| B. ES-DE Android + theme ala Netflix | Cepat siap, lengkap | Berbayar, rupa tak sama, berat di Mi Box, tak boleh kawal memori semasa lancar |
| C. Port EmulationStation Batocera ke Android | Theme jalan asli | Kerja berbulan-bulan, berat |

Faiz pilih **A**, kerana keutamaan buka game laju dan rupa ARTFLIX.

## 7. Reka bentuk

### 7.1 Aliran skrin
```
[Splash ringkas] → [Skrin Sistem] --A--> [Skrin Game] --A--> (emulator)
                        │  ▲  B              │  ▲ kembali dari emulator:
                        │  └─────────────────┘  fokus kekal pada game sama
                        └──MENU──> [Setting]
```
- Mula pertama kali (tiada folder ROM): terus ke Setting → pilih folder.
- Skrin Sistem hanya tunjuk sistem yang ada sekurang-kurangnya satu ROM.

### 7.2 Data
- **Folder ROM:** `<root>/<sistem>/` ikut nama folder Batocera (`snes`, `nes`, `gba`, `gb`, `gbc`, `megadrive`, `mastersystem`, `gamegear`, `psx`, `psp`, `n64`, `nds`, `pcengine`, `neogeo`, `fbneo`, `mame`, `ngp`, `wonderswan`, `atari2600`, `lynx`, `msx`, `c64`, `saturn`, `dreamcast`…). Folder lain diabaikan.
- **gamelist.xml:** baca `path`, `name`, `desc`, `releasedate`, `developer`, `publisher`, `genre`, `image`, `thumbnail`, `marquee`, `fanart`, `video`. Path media **diselesaikan ikut apa yang tertulis dalam gamelist** (relatif `./media/...` atau mutlak), bukan diandaikan.
- ROM tanpa entri gamelist tetap dipapar: nama dari nama fail, logo diganti teks nama (statik).
- **Cache:** hasil scan disimpan (SQLite/Room atau fail ringkas) berserta `lastModified` folder/gamelist. Buka app seterusnya baca cache dulu dan papar serta-merta, kemudian semak perubahan di latar belakang. Pendrive USB lambat, jadi jangan scan semula setiap kali.

### 7.3 Artwork sistem (dari ARTFLIX)
- Untuk setiap sistem yang disokong: gambar latar watak, logo sistem, nama paparan, tahun, pembuat, penerangan (BI).
- Dibundel dalam APK, ditukar ke **WebP pada 1920×1080 (latar) / saiz paparan (logo)**. Ini dibuat sekali di masa pembangunan dengan skrip. Sumber asal: repo `fagnerpc/Alekfull-ARTFLIX`.
- Sistem tanpa artwork ARTFLIX: latar gelap biasa + nama teks.

### 7.4 UI dan kelajuan
- **Android Views + RecyclerView** (bukan Compose) untuk start lebih cepat dan memori rendah di Mi Box. Senarai kanan ialah RecyclerView menegak; item fokus sentiasa di tengah.
- Fokus: `scaleX/Y` ditetapkan terus tanpa animator. Tiada `marquee`, tiada `ellipsize=marquee`.
- **Gambar:** Glide (atau Coil), **downsample ke saiz paparan sebenar**, latar `RGB_565`, logo `ARGB_8888`. Cache memori kecil (± 1/8 heap). Pra-muat latar item atas/bawah yang bersebelahan.
- **Tekan D-pad lama:** latar & info kiri dikemas kini **selepas fokus berhenti ±150 ms** (debounce). Senarai logo kekal bergerak tanpa tunggu imej besar.
- **Video latar (pilihan, asal off):** ExoPlayer/Media3, senyap, gelung, mula ±1 s selepas fokus berhenti, satu pemain sahaja diguna semula.
- Resolusi UI ikut paparan (biasanya 1080p di Mi Box), layout guna `dp` supaya sama di semua TV.

### 7.5 Lancar game (laluan kritikal)
Bila tekan `A`:
1. Hentikan dan lepaskan pemain video; `Glide.clearMemory()`; lepaskan bitmap latar.
2. Bina `Intent` untuk emulator sistem itu, kemudian `startActivity` terus. Tiada dialog, tiada skrin "loading".
3. `onTrimMemory` / `onStop`: lepaskan semua cache imej yang boleh dibina semula.
4. Bila kembali (`onResume`): papar semula skrin game dengan fokus pada game yang sama, muat semula imej dari cache cakera.

**Pemetaan emulator** dalam satu jadual (sistem → senarai calon mengikut keutamaan). App pilih calon pertama yang dipasang; Faiz boleh tukar dalam Setting. Calon awal (pakej & format intent **mesti disahkan pada peranti**, rujuk fail `es_find_rules.xml` Android dalam ES-DE untuk format semasa):

| Sistem | Calon (ikut keutamaan) |
|---|---|
| SNES | Snes9x EX+ → RetroArch (snes9x) |
| NES / GB / GBC / GBA / MD / SMS / GG / PCE / NGP / WS / Lynx / MSX / C64 / Neo Geo | app EmuEx .emu masing-masing → RetroArch |
| PSX | DuckStation → RetroArch (swanstation/pcsx_rearmed) |
| PSP | PPSSPP |
| N64 | RetroArch (mupen64plus_next) / Mupen64Plus FZ |
| NDS | melonDS / DraStic |
| Arcade (fbneo/mame) | RetroArch (fbneo / mame2003_plus) |
| Saturn / Dreamcast | Saturn.emu / Flycast / Redream (ditanda "mungkin perlahan di Mi Box") |

Jenis intent yang perlu disokong: `ACTION_VIEW` + path/URI fail (EmuEx, PPSSPP); extra khusus (DuckStation `bootPath`); RetroArch (`ROM`, `LIBRETRO`, `CONFIGFILE`). Jika emulator tiada: tunjuk mesej "Pasang X untuk main sistem ini", dan jangan crash.

### 7.6 Kawalan
| Butang | Skrin Sistem | Skrin Game |
|---|---|---|
| Atas/Bawah | tukar sistem | tukar game |
| A / OK | masuk sistem | main game |
| B / Back | — (keluar app jika ditekan dua kali) | kembali ke sistem |
| Menu / Start | Setting | Setting |
| L1/R1 (pad) | lompat 5 item | lompat ke huruf seterusnya |

### 7.7 Setting
- Folder ROM (pelayar folder sendiri, senaraikan semua volume `/storage/*`).
- Video latar: Off / On.
- Emulator ikut sistem: senarai sistem → pilih dari emulator yang dipasang.
- Scan semula library.
- Maklumat: versi, bilangan game.

## 8. Sasaran kelajuan (di Mi Box 3, release build)
- Buka app (cold start) → Skrin Sistem dipapar: **< 2 s** apabila cache wujud.
- Tekan `A` → `startActivity` dipanggil: **< 100 ms**.
- Tahan D-pad di senarai 500 game: tiada input hilang, frame drop jarang.
- Semasa game: proses frontend < 60 MB PSS.

## 9. Diputuskan oleh Faiz
- Pendekatan A (app sendiri, tiru ARTFLIX).
- Tiada PS2.
- Fokus: statik, lebih besar, tanpa animasi teks.
- Artwork game dari Skraper di PC; app hanya membaca.
- Folder ROM dipilih dalam Setting (pendrive atau dalaman).
- Mesti jalan di Mi Box 3 dan Android TV / Google TV lain.

## 10. Keputusan Claude (boleh diubah oleh Faiz)
- Nama sementara app: **RetroFlix** (package `com.chombb.retroflix`).
- Video latar ada tetapi asal **off**.
- Emulator dikesan automatik ikut keutamaan dalam jadual 7.5.
- Views + RecyclerView, bukan Compose.
- Artwork sistem ARTFLIX dibundel (WebP) dalam APK, bukan dibaca dari pendrive.
- Bahasa UI: Inggeris (ikut ARTFLIX).
- Tiada splash video; splash statik ringkas sahaja.

## 11. Diserahkan kepada pembina
- Sahkan nama pakej dan format intent setiap emulator pada peranti sebenar.
- Skrip tukar artwork ARTFLIX → WebP dan pilih fail yang tepat dari repo.
- Fon (pilih fon tebal sans-serif yang hampir dengan ARTFLIX, berlesen bebas).
- Konfigurasi signing untuk release APK.

## 12. Tambahan v0.2: muat turun gambar automatik (2026-11-27)

Faiz tak ada ruang di PC untuk Skraper, dan nak cara paling mudah. Keputusan:
- Scraper dalam app, **automatik** bila library dimuat (Setting: Auto download images, asal ON; Retry games without images).
- Kenal pasti game: database libretro dari APK Lemuroid (`tools/build_gamedb.py` → `assets/gamedb.sqlite`). Urutan: CRC32 (bukan arcade; fail ≤ 64 MB; .zip guna CRC entri pertama) → nama fail ROM → nama dinormalkan → awalan nama (≥ 6 aksara).
- Gambar: `thumbnails.libretro.com` Named_Snaps → Named_Titles → Named_Boxarts. Tiada logo atau penerangan (pilihan C: ScreenScraper kemudian, perlukan kunci developer).
- Simpan: folder app di drive yang sama (Android tak benarkan tulis ke folder ROM di USB pada Android 9), atau storage dalaman. Rekod dalam `files/scrape.txt`. Data `gamelist.xml` sentiasa diutamakan (Overlay).
- Thread latar keutamaan rendah; berhenti semasa game dimainkan; luar talian = berhenti tanpa rekod dan cuba lagi nanti.

## 13. Tambahan v0.4: emulator terbina dalam (2026-11-27)

Faiz nak app yang **terus boleh main** tanpa pasang emulator lain. Keputusan:
- Enjin LibretroDroid 0.14.0 (JitPack, sama dengan Lemuroid 1.17). Core diambil dari LemuroidCores 1.17.0, **armeabi-v7a sahaja**, dan dibundel dalam `jniLibs` (~25 MB dalam APK) supaya terus jalan tanpa internet.
- Sistem terbina dalam: lihat `core/BuiltinCores.kt`. N64 dikecualikan (core GLES3; Mi Box 3 cuma ada GLES2). PSP, NDS, Saturn dan Dreamcast kekal guna emulator luar.
- "Built-in" ialah pilihan pertama dan asal dalam Setting → Emulator.
- `GameActivity`: SRAM disimpan semasa onPause; save/load state melalui menu (aktiviti lut sinar, game dijeda melalui lifecycle). Menu dibuka dengan BACK remote / Mode / SELECT+START. ROM .zip diekstrak ke cache kecuali untuk arcade.

## 14. Tambahan v0.5: pendrive dahulu, core dimuat turun (2026-11-27)

Faiz nak semua fail berkaitan game disimpan dalam pendrive (TV hanya kalau tiada pendrive), dan core dimuat turun bila game ditekan. Keputusan:
- `MediaSink` (core): `DirSink` (folder ROM boleh ditulis, atau folder app), `SafSink` (Android 9/10: kebenaran folder melalui ACTION_OPEN_DOCUMENT_TREE, disahkan sama dengan folder ROM). Pemilihan dalam `storage/Sinks.kt`, ikut turutan: folder ROM → folder ROM dengan kebenaran → folder app di pendrive → TV.
- Gambar: `<sistem>/media/images/<rom>.png`. `gamelist.xml` digabung (`GamelistWriter`): entri sedia ada tak pernah ditimpa, hanya medan yang kosong diisi, dan `gamelist.xml.bak` disimpan sekali.
- Imbasan: `MediaFinder` guna gambar sedia ada mengikut nama ROM dalam folder biasa Skraper/ES/Batocera. Data `gamelist.xml` sentiasa diutamakan.
- Core: tidak lagi dibundel. `CoreStore` muat turun dari LemuroidCores 1.17.0 (armeabi-v7a) bila game dibuka, simpan salinan dalam `.retroflix/cores` di pendrive, dan jalankan salinan dalam TV (Android tak benarkan kod natif dijalankan dari USB).
- SRAM dan state: `.retroflix/saves`, `.retroflix/states` melalui sink yang sama; fallback ke storage TV.

## 15. Tambahan v0.6: preview, profile, auto save (2026-11-27)

- **Preview:** skrin tajuk (`Named_Titles`) dimuat turun berasingan ke `<sistem>/media/titles/`, dan direkod sebagai `<titleshot>`. Semasa game difokus, latar bertukar antara gameplay dan tajuk setiap 2.5 s. Video (kalau ada dan dihidupkan) menggantikan slideshow. Game yang di-scrape oleh v0.5 cuma ambil skrin tajuk sahaja.
- **Profile:** `.retroflix/profile.txt` (key=value). Disimpan 1 s selepas setiap perubahan setting, melalui sink yang sama. Bila pasang baru dan ada kebenaran storage, app cari profile di `/storage/*` (akar drive atau satu folder ke bawah) dan tawarkan restore. Folder ROM diambil dari lokasi profile itu sendiri.
- **Auto save & continue:** `.retroflix/states/<sys>/<rom>.auto.state` ditulis semasa onStop, dan dimuatkan selepas frame pertama. Setting asal ON.

## 16. Tambahan v0.7 (2026-11-28)

- **N64 terbina dalam:** `mupen64plus_next_gles2` dari libretro buildbot (nightly, armeabi-v7a, .so.zip). `CoreStore` ekstrak zip selepas muat turun. Pilihan kelajuan: dynarec, 320x240, frame duping ikut setting Frameskip. Kunci pilihan ni belum disahkan dari binari core; kalau core tak kenal sesuatu kunci, ia diabaikan sahaja.
- **Gambar lebih cepat:** `ScrapeJob` guna 4 pekerja (thread keutamaan rendah). `ScrapeQueue.bump()` membolehkan game yang sedang difokus terus diproses dulu. `onGameDone` segarkan skrin untuk game tu dengan segera.
- **Skrin tak tidur** (`FLAG_KEEP_SCREEN_ON`) selagi muat turun berjalan, supaya screen saver tak menghentikannya.
- Stub semakan jenis disimpan dalam repo (`tools/typecheck/`).
