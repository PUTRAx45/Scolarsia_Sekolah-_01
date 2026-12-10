@echo off
chcp 65001 >nul

cd /d C:\firebase-docker
docker compose up -d

cd /d "%~dp0backend"
powershell -Command "$conn = Get-NetTCPConnection -LocalPort 3000 -State Listen -ErrorAction SilentlyContinue; if (-not $conn) { exit 1 } else { exit 0 }" >nul 2>&1
if %errorLevel% NEQ 0 (
    start "Scolarsia Backend Server" /min cmd /c "npm start"
)

adb reverse tcp:3000 tcp:3000 >nul 2>&1
adb reverse tcp:8081 tcp:8081 >nul 2>&1
adb reverse tcp:9099 tcp:9099 >nul 2>&1
