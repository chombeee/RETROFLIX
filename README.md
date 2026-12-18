# RetroFlix

Frontend game retro untuk Android TV / Google TV dengan rupa **Alekfull ARTFLIX** (Batocera). App ni tak buat emulasi sendiri: dia papar library game kau dan lancarkan emulator yang dah dipasang.

> Artwork sistem diambil dari theme Alekfull ARTFLIX (fagnerpc). Theme tu **tak dibenarkan untuk kegunaan komersial**, jadi app ni untuk guna sendiri sahaja.

---

## 1. Build APK (Windows)

**Paling mudah:** double-click **`build.bat`**. Dia akan:
- build release APK, kemudian simpan sebagai `out\vX.Y.Z.apk` (nama siap untuk GitHub Release)
- tulis `release\version.json` untuk OTA (versi dibaca dari `app/build.gradle.kts`)
- tanya IP TV; kalau diisi, terus pasang guna ADB

Atau taip sendiri dalam cmd:

Ekstrak folder `RetroFlix`, kemudian buka **cmd** dalam folder tu:

```bat
cd /d C:\path\ke\RetroFlix
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
java -version
call gradlew.bat clean assembleRelease --no-daemon "-Dorg.gradle.java.home=%JAVA_HOME%"
if exist app\build\outputs\apk\release\app-release.apk (explorer app\build\outputs\apk\release) else (echo BUILD GAGAL - semak error di atas)
```

Hasil: `app\build\outputs\apk\release\app-release.apk`. APK ni ditandatangan dengan debug key PC kau, jadi boleh terus dipasang.

Kali pertama build akan muat turun Gradle 8.9 dan library (Glide, Media3, LibretroDroid dari JitPack), jadi ambil masa sikit.

---

## 2. Sediakan ROM

Susun ROM dalam satu folder sistem untuk setiap konsol, kemudian salin ke **pendrive** atau storage dalaman TV. Nama folder boleh ikut Batocera (`snes`, `psx`) **atau nama biasa**: `PLAY STATION`, `GAME BOY COLOR`, `SEGA MEGADRIVE`, `NINTENDO ENTERTAINMENT SYSTEM`, `CAPCOM PLAY SYSTEM 123` dan lain-lain. Huruf besar/kecil dan jarak tak penting. Dua folder untuk sistem yang sama (contohnya `NES` dan `NINTENDO ENTERTAINMENT SYSTEM`) akan digabungkan. Senarai penuh: `core/FolderNames.kt`.

```
ROMS/
  snes/        Super Mario World.sfc ...
  nes/  gba/  gb/  gbc/  megadrive/  mastersystem/  gamegear/
  psx/  psp/  n64/  nds/  pcengine/  neogeo/  fbneo/  mame/ ...
```

### Gambar game: automatik, disimpan dalam pendrive
Kau **tak perlu Skraper**. Masa scan, RetroFlix guna dulu apa yang **dah ada** dalam folder sistem:
- `gamelist.xml` (dari Skraper / Batocera / EmulationStation)
- gambar yang namanya sama dengan ROM dalam `media/images`, `media/screenshots`, `media/fanart`, `media/marquees`, `media/wheel`, `images`, `downloaded_images`, `snaps` dan lain-lain

Untuk game yang **belum ada gambar**, bila TV ada internet RetroFlix akan (4 game serentak, dan **game yang kau sedang tengok didahulukan**; skrin tak tidur selagi muat turun berjalan):
1. Kenal pasti game guna database libretro dalam app (CRC32, nama fail, nama game).
2. Muat turun screenshot dari repo GitHub `libretro-thumbnails` (pelayan lama `thumbnails.libretro.com` dah tak boleh dipercayai). App muat turun senarai nama gambar untuk setiap sistem sekali (disimpan 14 hari), jadi nama ROM yang tak sama tepat (contoh `Tekken 6.iso` atau `pokemon_fire_red.gba`) tetap jumpa gambar yang betul, ikut region ROM.
   Gambar yang gagal sebab internet putus atau tak dapat disimpan **tidak** ditanda "tiada gambar". Ia akan dicuba semula. Game yang memang tiada gambar dicuba semula selepas beberapa scan.
3. Simpan screenshot gameplay ke **`ROMS/<sistem>/media/images/<nama ROM>.png`**, skrin tajuk ke **`ROMS/<sistem>/media/titles/<nama ROM>.png`**, dan tambah entri (`<image>`, `<titleshot>`) dalam **`ROMS/<sistem>/gamelist.xml`**. Entri asal tak diubah, dan salinan asal disimpan sekali sebagai `gamelist.xml.bak`.

**Tempat simpan gambar** (Setting → **Gambar game** → *Simpan gambar di*), kau pilih:
- **Folder yang aku pilih** (asal): pilih mana-mana folder dalam pendrive atau TV guna pelayar fail. Gambar disimpan di `<folder>/<sistem>/media/images/` dan `media/titles/`, dan dijumpai semula masa scan.
- **Folder ROM**: macam versi lama (ikut turutan di bawah).
- **Memori TV**: dalam app sahaja (hilang kalau app dibuang).

Kalau folder yang dipilih tak boleh ditulis (pendrive tercabut dsb.), app guna turutan *Folder ROM* di bawah:
1. **Folder ROM dalam pendrive.** Ini terus jalan kat Android 11+ dan kat ROM folder dalam storage TV.
2. **Android 9/10 dengan pendrive (Mi Box 3):** tekan baris tu sekali, pilih folder `ROMS` dalam skrin Android, kemudian tekan *Allow*. Lepas tu semua disimpan dalam folder ROM.
3. Kalau TV tak ada skrin pemilih folder tu, gambar disimpan dalam folder RetroFlix di pendrive yang sama (`Android/data/com.chombb.retroflix/files`).
4. Kalau tiada pendrive langsung, gambar disimpan dalam TV.

### Preview semasa scroll
Bila kau berhenti di satu game, latar bertukar antara **gameplay** dan **skrin tajuk** setiap 2.5 saat. Kalau ada video dalam pendrive (`media/videos/<nama ROM>.mp4` atau `<video>` dalam gamelist) dan **Setting → Background video: ON**, video tu dimainkan sebagai preview.

### Pilihan: Skraper di PC
Kalau kau nak logo dan penerangan penuh macam Batocera, kau masih boleh guna **Skraper** (frontend Batocera, media: Wheel → marquee, Fanart, Screenshot). Data dari `gamelist.xml` Skraper sentiasa diutamakan berbanding gambar automatik.

---

## 3. Emulator: dah ada dalam app

**Tak perlu pasang apa-apa.** Tekan PLAY, dan game terus jalan dalam RetroFlix. Enjinnya LibretroDroid, sama dengan Lemuroid.

**Kali pertama** kau main sesuatu sistem, RetroFlix muat turun core sistem tu secara automatik (1–45 MB, dari GitHub LemuroidCores 1.17.0, sama dengan Lemuroid). Core tu disimpan dalam `ROMS/.retroflix/cores/` di pendrive, dan satu salinan disalin ke dalam TV. Android cuma benarkan enjin dijalankan dari storage dalam app. Kalau kau pasang semula app atau tukar TV, core disalin semula dari pendrive tanpa internet.

**Save game** (SRAM) dan **save state** pun disimpan dalam pendrive, di `ROMS/.retroflix/saves/` dan `ROMS/.retroflix/states/`.

Core ikut sistem:

| Sistem | Core terbina dalam |
|---|---|
| NES | FCEUmm |
| SNES | Snes9x |
| Game Boy / Color | Gambatte |
| GBA | mGBA |
| Mega Drive, Master System, Game Gear, SG-1000, Sega CD | Genesis Plus GX |
| PlayStation | PCSX ReARMed |
| PC Engine / CD | PCE Fast |
| Neo Geo Pocket / Color | Mednafen NGP |
| WonderSwan / Color | Beetle Cygne |
| Atari Lynx / 2600 / 7800 | Handy / Stella / ProSystem |
| Arcade, Neo Geo, CPS1/2/3 (folder `fbneo`, `arcade`, `neogeo`, `cps1`, `cps2`, `cps3`) | FBNeo |
| MAME | MAME 2003-Plus |

**Setting → Frameskip**: *Auto* (asal) mengekalkan kelajuan game bila TV tak sempat lukis setiap frame. Ia digunakan untuk Mega Drive, PS1, GBA, Arcade, PC Engine, Lynx dan WonderSwan.
**Setting → Game picture**: Sharp (paling ringan, asal) / Smooth / CRT / LCD.
**ROM dalam .zip**: tak perlu ekstrak. Untuk SNES, NES, GB/GBC dan GBA, ROM dibaca terus dari zip ke memori. Untuk sistem lain, app keluarkan fail ke folder sementara secara automatik.

**Semasa main:**
- **BACK** (remote), butang **Home/Mode** gamepad, atau **SELECT + START** akan buka menu: Resume · Save state · Load state · Reset · Exit.
- Save dalam game (SRAM) disimpan secara automatik.
- Kalau main guna remote saja: D-pad = arah, OK = butang A, MENU = START.

**BIOS (untuk sistem tertentu sahaja):** buat folder `bios` di sebelah folder sistem (`ROMS/bios/`):
- Sega CD: `bios_CD_U.bin`, `bios_CD_E.bin`, `bios_CD_J.bin`
- PlayStation: pilihan saja (`scph5501.bin`), sebab tanpa BIOS pun game dah jalan
- Neo Geo: `neogeo.zip` letak dalam folder yang sama dengan ROM (`ROMS/neogeo/`)

**Nintendo 64** pun main terus dalam app (Mupen64Plus-Next versi GLES2 dari pelayan libretro, sesuai dengan cip grafik Mi Box 3). Game ringan (Super Mario 64, Mario Kart 64) biasanya boleh dimain. Game berat (GoldenEye, Conker, Perfect Dark) akan perlahan di Mi Box 3.

**PSP di Mi Box 3 / TV box GLES 2:** cip grafik Mali-450 tak ada OpenGL ES 3, jadi mod GPU PPSSPP boleh buat app crash. RetroFlix kesan perkara ni dan **paksa mod Software** secara automatik. Kalau mod GPU pernah crash, kali seterusnya terus guna Software. Game jalan dalam proses berasingan (`:game`), jadi kalau emulator crash, skrin utama RetroFlix tak ikut tertutup, dan mesej ralat keluar dalam Bahasa Melayu. Game 2D / ringan OK; game 3D berat akan perlahan dalam mod Software. Itu had perkakasan, dan untuk game macam tu PPSSPP standalone lebih laju. ISO besar diekstrak ke pendrive kalau memori TV penuh.

**PSP** kini built-in (PPSSPP, ~17 MB + ~11 MB fail sokongan dimuat turun kali pertama). Zip Redump (ISO dalam .zip) dibuka sendiri; .7z kena unzip di PC dulu. **Masih perlukan emulator luar** (berat untuk Mi Box): NDS, Saturn, Dreamcast. Pilih emulator dalam **Setting → Emulator · <sistem>**. Pilihan "Built-in" sentiasa ada di atas sekali untuk sistem yang disokong.

---

## 3b. Profile dalam pendrive (backup & restore)

Setiap setting yang kau ubah disimpan sendiri ke **`ROMS/.retroflix/profile.txt`** dalam pendrive.

Semua yang diperlukan untuk main ada dalam pendrive:

| Dalam pendrive | Fail |
|---|---|
| Setting (frameskip, gambar, emulator pilihan, video…) | `ROMS/.retroflix/profile.txt` |
| Save game / save state / auto save | `ROMS/.retroflix/saves/`, `ROMS/.retroflix/states/` |
| Core emulator | `ROMS/.retroflix/cores/` |
| Gambar + gamelist | `ROMS/<sistem>/media/…`, `ROMS/<sistem>/gamelist.xml` |

**TV baru atau pasang semula:** pasang RetroFlix, benarkan akses storage, dan cucuk pendrive. App akan tanya **"Restore RetroFlix profile?"**. Tekan **Restore**, dan semuanya kembali.
Kebenaran Android (akses storage, *Allow writing to USB*) kena diberi semula di setiap TV.

Setting → **Save & profile** → *Simpan profile sekarang* / *Restore dari pendrive* / *Restore dari fail…*. Kau boleh pilih **folder profile** sendiri (salinan `profile.txt` disimpan di situ juga) dan **folder log** (log ralat game).

> Kalau pendrive kau sampai ke tahap "RetroFlix folder on pendrive" (TV tak ada skrin pemilih folder), profile disimpan dalam `Android/data/...` dan **akan terpadam bila app dibuang**. Untuk backup penuh, pastikan Setting tunjuk *Pendrive ROM folder ✓*.

### Auto save & Continue
**Setting → Auto save & continue: ON** (asal). Bila kau keluar game (Exit, butang HOME, atau TV ditutup), keadaan game disimpan. Lain kali buka game tu, ia terus sambung dari tempat yang sama. Untuk mula dari awal: BACK → **Reset game**.

---

## 4. Guna app

- Kali pertama dibuka, app terus ke **Setting** → **Game & folder** → **Folder game** → pelayar fail. Pilih drive (nama + ruang kosong ditunjuk), masuk folder `ROMS` → **✔ Guna folder ini**. Atau tekan **🔍 Cari folder ROM automatik**: app cari folder yang ada folder sistem (snes, psx, psp…) dalam semua drive.
- Pelayar fail yang sama digunakan untuk folder gambar, folder log dan folder profile. Ada butang **Buat folder baru**, dan folder yang tak boleh ditulis ditanda.
- Skrin utama tunjuk kedudukan (contoh `PlayStation Portable   3 / 24`) dan progres muat turun gambar.
- Remote / gamepad:
  - **▲▼**: pilih
  - **◀▶ / L1 R1**: lompat 5 item
  - **OK / A**: masuk / main
  - **BACK / B**: kembali (tekan dua kali di skrin sistem untuk keluar)
  - **MENU / START**: Setting
- **Setting → Background video**: OFF secara asal (paling licin).
- **Setting → Rescan library**: guna selepas tambah game baru.

### Kebenaran storage
- **Android 9 (Mi Box 3)**: akan keluar dialog "Allow", tekan Allow.
- **Android 11+ / Google TV**: app buka skrin "All files access". Kalau TV tu tiada skrin tersebut, jalankan arahan ni dari PC:
  ```
  adb shell appops set com.chombb.retroflix MANAGE_EXTERNAL_STORAGE allow
  ```

---

## 4b. Kalau skrin utama lama "Memuatkan"
Skrin loading tunjuk apa yang sedang diimbas (contoh `Mengimbas PlayStation Portable… (3 / 12)`). Kalau lebih 20 saat tak siap, RetroFlix simpan **`retroflix_log.txt`** sendiri (dalam folder log yang dipilih, atau folder ROM / pendrive / Download) dan tunjuk lokasinya. Hantar fail tu untuk semakan.

**Jenis TV:** APK ni ada untuk ARM 32-bit (Mi Box 3), ARM 64-bit (TV / Google TV baru) dan x86. Core emulator dimuat turun ikut CPU TV, dan backup dalam pendrive diasingkan ikut jenis CPU (`.retroflix/cores`, `.retroflix/cores-arm64-v8a`…).

## 5. Kalau game tak terbuka

Nama pakej dan activity emulator diambil dari rujukan ES-DE. Ada versi emulator yang mungkin berbeza:
1. Cuba emulator lain untuk sistem tu dalam Setting.
2. Beritahu Claude nama emulator dan mesej yang keluar. Definisinya ada dalam `app/src/main/java/com/chombb/retroflix/core/Emulators.kt`.

---

## 6. OTA update (macam GlassTV)

Setiap kali RetroFlix dibuka, ia semak `release/version.json` dalam repo ni. Kalau `versionCode` dalam fail tu lebih tinggi daripada versi yang dipasang, keluar kotak **Update available → Install**. App muat turun APK dari GitHub Releases, kemudian buka skrin pasang Android. Kau juga boleh semak sendiri melalui **Setting → Check for update**.

> Repo mesti **Public**, sebab TV tak boleh muat turun dari repo Private.

### Cara keluarkan update baru (contoh v0.4.0)
1. Dalam `app/build.gradle.kts`, naikkan `versionCode` (contohnya 3 → **4**) dan `versionName` (→ **"0.4.0"**).
2. Build: `call gradlew.bat clean assembleRelease ...`
3. Tukar nama `app-release.apk` kepada **`v0.4.0.apk`**.
4. Di GitHub, pergi ke **Releases → Draft a new release**. Tag **`v0.4.0`**, lampirkan `v0.4.0.apk`, kemudian tekan **Publish**.
5. Kemas kini `release/version.json` dan push ke `main`:
   ```json
   {
     "versionCode": 4,
     "versionName": "0.4.0",
     "apkUrl": "https://github.com/chombeee/RETROFLIX/releases/download/v0.4.0/v0.4.0.apk",
     "notes": "Apa yang baru"
   }
   ```

**Penting:**
- Buat langkah 4 (upload APK) **sebelum** langkah 5. Kalau `version.json` dikemas kini dulu, TV akan cuba muat turun APK yang belum wujud.
- `versionCode` mesti naik setiap kali. Kalau sama, TV takkan nampak update.
- APK ditandatangan dengan `keystore/retroflix.jks` (build.bat salin debug key PC kau ke situ kali pertama). **Backup folder `keystore`**: tanpa fail tu, build di PC lain guna key lain dan Android tolak update ("App not installed"). Folder ni tak di-push ke GitHub.
- Kali pertama: Android akan minta kau benarkan RetroFlix memasang app (**Install unknown apps**). Benarkan, kemudian buka **Setting → Check for update** sekali lagi.

---

## Untuk developer

- `tools/run_core_tests.sh`: jalankan unit test logik teras tanpa Android SDK.
- `tools/typecheck.sh`: semak jenis semua kod app terhadap stub API Android (`tools/typecheck/gen_stubs.py`), tanpa Android SDK.

- `core/`: logik Kotlin tulen (baca `gamelist.xml`, scan ROM, cache, spesifikasi lancar emulator) beserta unit test JUnit. Jalankan dengan `gradlew.bat :app:testReleaseUnitTest`.
- `tools/build_gamedb.py <libretro-db.sqlite>`: jana `assets/gamedb.sqlite` (database dari APK Lemuroid).
- `tools/import_artflix.py <clone ARTFLIX>`: jana semula artwork sistem (`assets/sys/`), fon, dan `SystemInfo.kt`.
- Design: `docs/superpowers/specs/2026-11-27-retroflix-design.md` · Pelan: `docs/superpowers/plans/2026-11-27-retroflix.md`
