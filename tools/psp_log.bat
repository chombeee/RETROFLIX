@echo off
REM ============================================================
REM  RetroFlix - ambil log PSP dari TV (guna ADB)
REM ============================================================
setlocal
cd /d "%~dp0"
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not exist "%ADB%" (
  echo  [GAGAL] adb.exe tak jumpa di %ADB%
  pause
  exit /b 1
)

set /p TVIP=IP TV (contoh 192.168.1.50): 
"%ADB%" disconnect >nul 2>&1
"%ADB%" connect %TVIP%:5555
echo.
echo  Kalau TV keluar popup "Allow USB debugging?", tekan ALLOW (tick "Always allow").
echo  Lepas tu tekan apa-apa butang kat sini...
pause >nul
"%ADB%" -s %TVIP%:5555 get-state >nul 2>&1
if errorlevel 1 (
  echo  [GAGAL] Tak dapat sambung ke TV. Semak IP dan USB debugging di TV.
  pause
  exit /b 1
)

echo.
echo  Versi RetroFlix dalam TV:
"%ADB%" -s %TVIP%:5555 shell dumpsys package com.chombb.retroflix | findstr /i "versionName"
"%ADB%" -s %TVIP%:5555 shell getprop ro.product.model
"%ADB%" -s %TVIP%:5555 shell getprop ro.build.version.release

"%ADB%" -s %TVIP%:5555 logcat -c
echo.
echo  ===========================================================
echo   SEKARANG: buka game PSP tu kat TV, tunggu sampai error
echo   keluar (atau 1 minit). Lepas tu tekan apa-apa butang sini.
echo  ===========================================================
pause >nul

if not exist out mkdir out
"%ADB%" -s %TVIP%:5555 logcat -d -v time > out\psp_log_full.txt
findstr /i "libretro ppsspp retroflix AndroidRuntime DEBUG libc GLES EGL mali" out\psp_log_full.txt > out\psp_log.txt

echo.
echo  Siap. Hantar fail ni kat Claude:  out\psp_log.txt
echo  (kalau kecik sangat, hantar out\psp_log_full.txt)
start "" "%cd%\out"
pause
