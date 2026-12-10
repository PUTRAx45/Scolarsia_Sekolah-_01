@echo off
chcp 65001 >nul
echo ======================================================
echo 🚀 MEMPERSATUKAN & MEMPERSIAPKAN LAYANAN LOKAL SCOLARSIA
echo ======================================================

docker info >nul 2>&1
if errorlevel 1 (
    echo [MERAH] Docker belum berjalan. Buka Docker Desktop lalu jalankan ulang skrip ini.
    exit /b 1
)

cd /d C:\firebase-docker
docker compose up -d >nul 2>&1

cd /d "%~dp0backend"
powershell -Command "$conn = Get-NetTCPConnection -LocalPort 3000 -State Listen -ErrorAction SilentlyContinue; if (-not $conn) { exit 1 } else { exit 0 }" >nul 2>&1
if %errorLevel% NEQ 0 (
    echo 🌐 Menjalankan Backend Node.js di Port 3000...
    set FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099
    set FIRESTORE_EMULATOR_HOST=127.0.0.1:8081
    start "Scolarsia Backend Server" /min cmd /c "npm start"
)

echo ⏳ Menunggu port 3000, 9099, dan 8081 siap...
set /a tries=0
:wait
set /a tries+=1
set ready=1
for %%P in (3000 9099 8081) do (
    netstat -ano | findstr /R /C:":%%P .*LISTENING" >nul || set ready=0
)
if "%ready%"=="1" goto ready
if %tries% GEQ 40 goto timeout
timeout /t 1 /nobreak >nul
goto wait

:ready
echo.
echo 📱 Mengonfigurasi ADB Reverse Port Forwarding...
powershell -Command "adb devices | ForEach-Object { if ($_ -match '^(\S+)\s+device$') { $serial = $matches[1]; if (-not $serial.StartsWith('emulator-')) { Write-Host \"Forwarding ADB ke $serial...\"; adb -s $serial reverse tcp:3000 tcp:3000; adb -s $serial reverse tcp:9099 tcp:9099; adb -s $serial reverse tcp:8081 tcp:8081 } } }" >nul 2>&1

echo.
echo ======================================================
echo ✅ STATUS LAYANAN LOKAL LAPTOP (HIJAU / ONLINE)
echo ======================================================
powershell -Command "$ip = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.InterfaceAlias -match 'Wi-Fi' -and $_.IPAddress -notlike '169.*' }).IPAddress; Write-Host \"📡 IP LAN Laptop: $ip\""
echo   • Backend API (3000)  : [ONLINE]
echo   • Auth Emulator (9099): [ONLINE]
echo   • Firestore (8081)    : [ONLINE]
echo ======================================================
exit /b 0

:timeout
echo.
echo ❌ [MERAH] Batas waktu 40 detik terlampaui. Beberapa port belum LISTENING.
exit /b 1
