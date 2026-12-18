@echo off
REM ============================================================
REM  Sediakan kunci (signing key) untuk GitHub, SEKALI sahaja.
REM  GitHub perlukan kunci yang sama dengan APK di TV, kalau tak
REM  TV tolak update ("App not installed").
REM ============================================================
cd /d "%~dp0.."
set "KEY=keystore\retroflix.jks"
if not exist "%KEY%" set "KEY=%USERPROFILE%\.android\debug.keystore"
if not exist "%KEY%" (
  echo [GAGAL] Kunci tak dijumpai: keystore\retroflix.jks atau %USERPROFILE%\.android\debug.keystore
  echo Guna PC yang dulu build APK RetroFlix.
  pause
  exit /b 1
)
echo Kunci: %KEY%
certutil -f -encode "%KEY%" "%TEMP%\retroflix_key.txt" >nul
echo.
echo  1. Notepad akan buka. Tekan Ctrl+A, kemudian Ctrl+C.
echo  2. Buka github.com/chombeee/RETROFLIX/settings/secrets/actions
echo  3. New repository secret
echo       Name:   RETROFLIX_KEYSTORE
echo       Secret: tampal (Ctrl+V)
echo  4. Add secret. Kemudian tutup notepad (fail tu dipadam sendiri).
echo.
notepad "%TEMP%\retroflix_key.txt"
del "%TEMP%\retroflix_key.txt"
pause
