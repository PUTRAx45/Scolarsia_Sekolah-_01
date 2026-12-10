@echo off
chcp 65001 >nul
echo ======================================================
echo 🛠️ PERBAIKI KONEKSI ADB & STATUS PORT SCOLARSIA
echo ======================================================

echo.
echo 📱 Menjalankan ADB Reverse Port Forwarding per Perangkat Fisik...
powershell -Command "adb devices | ForEach-Object { if ($_ -match '^(\S+)\s+device$') { $serial = $matches[1]; if (-not $serial.StartsWith('emulator-')) { Write-Host \"Forwarding ADB untuk $serial...\"; adb -s $serial reverse tcp:3000 tcp:3000; adb -s $serial reverse tcp:9099 tcp:9099; adb -s $serial reverse tcp:8081 tcp:8081 } } }"

echo.
echo ======================================================
echo 📊 RINGKASAN STATUS KONEKSI LAYANAN
echo ======================================================
powershell -Command "$ip = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.InterfaceAlias -match 'Wi-Fi' -and $_.IPAddress -notlike '169.*' }).IPAddress; Write-Host \"📡 IP Wi-Fi Laptop: $ip\""
powershell -Command "$b = (Get-NetTCPConnection -LocalPort 3000 -State Listen -ErrorAction SilentlyContinue); if ($b) { Write-Host '  • Backend API (3000)  : [HIJAU / ONLINE]' -ForegroundColor Green } else { Write-Host '  • Backend API (3000)  : [MERAH / OFFLINE]' -ForegroundColor Red }"
powershell -Command "$a = (Get-NetTCPConnection -LocalPort 9099 -State Listen -ErrorAction SilentlyContinue); if ($a) { Write-Host '  • Auth Emulator (9099): [HIJAU / ONLINE]' -ForegroundColor Green } else { Write-Host '  • Auth Emulator (9099): [MERAH / OFFLINE]' -ForegroundColor Red }"
powershell -Command "$f = (Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue); if ($f) { Write-Host '  • Firestore (8081)    : [HIJAU / ONLINE]' -ForegroundColor Green } else { Write-Host '  • Firestore (8081)    : [MERAH / OFFLINE]' -ForegroundColor Red }"
echo ======================================================
echo.
pause
