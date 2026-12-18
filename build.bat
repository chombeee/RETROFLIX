@echo off
REM Run inside "cmd /k" so the window never closes by itself (even on errors).
if not "%~1"=="--inner" (
  cmd /k ""%~f0" --inner"
  exit /b
)
REM ============================================================
REM  RetroFlix - build release APK + version.json (+ install ADB)
REM  Double-click fail ni. Hasil dalam folder "out".
REM ============================================================
setlocal
cd /d "%~dp0"

set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"

REM --- Baca versi dari app\build.gradle.kts ---
for /f "tokens=3" %%a in ('findstr /c:"versionCode = " app\build.gradle.kts') do set "VCODE=%%a"
for /f "tokens=2 delims==" %%a in ('findstr /c:"versionName = " app\build.gradle.kts') do set "VNAME=%%a"
set "VNAME=%VNAME: =%"
set "VNAME=%VNAME:"=%"
echo.
echo  RetroFlix v%VNAME% (versionCode %VCODE%)
echo.

java -version
if errorlevel 1 (
  echo [GAGAL] Java tak dijumpai di "%JAVA_HOME%"
  exit /b 1
)

REM --- Kunci (signing key) tetap: Android tolak update yang guna key lain ---
REM Kali pertama, debug key PC ni disalin ke keystore\retroflix.jks. Simpan / backup fail tu.
if exist keystore\retroflix.jks goto keyready
if not exist "%USERPROFILE%\.android\debug.keystore" goto keyready
if not exist keystore mkdir keystore
copy /y "%USERPROFILE%\.android\debug.keystore" keystore\retroflix.jks >nul
echo  [INFO] Debug key PC ni disalin ke keystore\retroflix.jks - BACKUP fail ni.
:keyready

call gradlew.bat clean assembleRelease --no-daemon "-Dorg.gradle.java.home=%JAVA_HOME%"
REM Gradle names the APK after its version (see app\build.gradle.kts): v%VNAME%.apk
set "BUILT=app\build\outputs\apk\release\v%VNAME%.apk"
if not exist "%BUILT%" if exist app\build\outputs\apk\release\app-release.apk set "BUILT=app\build\outputs\apk\release\app-release.apk"
if not exist "%BUILT%" (
  echo.
  echo [GAGAL] Build tak berjaya - salin error di atas dan hantar kat Claude.
  exit /b 1
)

REM --- APK untuk GitHub Release: nama sama dengan apkUrl dalam version.json ---
if not exist out mkdir out
del /q out\*.apk 2>nul
copy /y "%BUILT%" "out\v%VNAME%.apk" >nul

REM --- version.json untuk OTA (nota dari release\notes.txt, baris pertama) ---
if not exist release mkdir release
set "NOTES=RetroFlix v%VNAME%"
if exist release\notes.txt set /p NOTES=<release\notes.txt
REM JSON: tukar \ jadi / dan " jadi ' supaya version.json tak rosak
set "NOTES=%NOTES:\=/%"
set "NOTES=%NOTES:"='%"
(
echo {
echo   "versionCode": %VCODE%,
echo   "versionName": "%VNAME%",
echo   "apkUrl": "https://github.com/chombeee/RETROFLIX/releases/download/v%VNAME%/v%VNAME%.apk",
echo   "notes": "%NOTES%"
echo }
) > release\version.json

echo.
echo  [SIAP] out\v%VNAME%.apk
echo  [SIAP] release\version.json  (versionCode %VCODE%)
echo.
echo  Langkah OTA:
echo   1. GitHub ^> Releases ^> Draft new release, tag v%VNAME%, upload out\v%VNAME%.apk, Publish
echo   2. Lepas tu baru push release\version.json ke main
echo.

REM --- Pilihan: install terus ke TV guna ADB ---
set "TVIP="
set "FAILED="
set /p TVIP=IP TV untuk install terus guna ADB (contoh 192.168.1.50, Enter = skip): 
if "%TVIP%"=="" goto done
"%ADB%" connect %TVIP%:5555
"%ADB%" -s %TVIP%:5555 install -r "out\v%VNAME%.apk" > out\adb_install.txt 2>&1
type out\adb_install.txt
findstr /c:"Success" out\adb_install.txt >nul
if not errorlevel 1 goto installok
set "FAILED=1"
echo.
echo  [GAGAL] Install ke TV tak berjaya. Sebab:
findstr /c:"UPDATE_INCOMPATIBLE" /c:"SIGNATURES" out\adb_install.txt >nul
if not errorlevel 1 echo   - APK ni guna signing key lain dari RetroFlix dalam TV. Uninstall dulu: "%ADB%" -s %TVIP%:5555 uninstall com.chombb.retroflix  - setting dan save dalam pendrive selamat.
findstr /c:"VERSION_DOWNGRADE" out\adb_install.txt >nul
if not errorlevel 1 echo   - versionCode APK ni lebih rendah dari yang dalam TV. Naikkan versionCode dalam app\build.gradle.kts.
findstr /c:"INSUFFICIENT_STORAGE" out\adb_install.txt >nul
if not errorlevel 1 echo   - Memori TV penuh. Buang app / fail lain dalam TV dulu.
findstr /c:"NO_MATCHING_ABIS" /c:"OLDER_SDK" out\adb_install.txt >nul
if not errorlevel 1 echo   - TV ni tak sokong APK ni - hantar fail out\adb_install.txt kat Claude.
findstr /c:"unable to connect" /c:"cannot connect" /c:"no devices" /c:"not found" out\adb_install.txt >nul
if not errorlevel 1 echo   - Tak dapat sambung ke TV. Semak IP dan ADB / USB debugging di TV.
goto done
:installok
echo.
echo  [BERJAYA] RetroFlix v%VNAME% dah dipasang di TV %TVIP%

:done
REM --- Buka folder out dengan APK terpilih ---
explorer /select,"%~dp0out\v%VNAME%.apk"

REM --- OTA langkah 1: GitHub Release (tag + tajuk dah diisi) ---
echo.
echo  ============================================================
echo   OTA LANGKAH 1: GitHub Release
echo   Browser dibuka. Tarik out\v%VNAME%.apk ke kotak "Attach binaries",
echo   kemudian tekan "Publish release".
echo  ============================================================
start "" "https://github.com/chombeee/RETROFLIX/releases/new?tag=v%VNAME%&title=RetroFlix%%20v%VNAME%"
echo.
echo  Bila release dah PUBLISH, tekan apa-apa kekunci untuk langkah 2...
pause >nul

REM --- OTA langkah 2: version.json (disalin ke clipboard) ---
type release\version.json | clip
start "" notepad "%~dp0release\version.json"
echo.
echo  ============================================================
echo   OTA LANGKAH 2: release/version.json  (DAH DISALIN KE CLIPBOARD)
echo   Di GitHub: Ctrl+A, Ctrl+V, kemudian "Commit changes".
echo  ============================================================
echo.
type release\version.json
echo.
start "" "https://github.com/chombeee/RETROFLIX/edit/main/release/version.json"
echo  Siap. TV akan nampak update bila RetroFlix dibuka (tunggu 1-5 minit).
echo  Tetingkap ni boleh ditutup bila kau dah selesai.
echo.
exit /b 0
