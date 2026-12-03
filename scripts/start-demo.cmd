@echo off
setlocal

set "APP_DIR=%~dp0AlmedaOptical"
for %%I in ("%APP_DIR%") do set "APP_DIR=%%~fI"
set "APP_EXE=%APP_DIR%\AlmedaOptical.exe"
set "APP_LOG=%APP_DIR%\logs\almeda-optical.log"

if not exist "%APP_EXE%" (
  echo ERROR: AlmedaOptical.exe was not found beside this launcher.
  pause
  exit /b 1
)

if not exist "%APP_DIR%\.env.example" (
  echo ERROR: The database settings template .env.example is missing from the AlmedaOptical folder.
  pause
  exit /b 1
)

if not exist "%APP_DIR%\.env" (
  copy /y "%APP_DIR%\.env.example" "%APP_DIR%\.env" >nul
  if errorlevel 1 (
    echo ERROR: Could not create the database settings file in:
    echo "%APP_DIR%"
    pause
    exit /b 1
  )
  echo A new .env file was created inside the app folder.
  echo Set its MySQL password in Notepad. Leave it blank only if the MySQL account has no password.
  start "" notepad.exe "%APP_DIR%\.env"
  echo Save and close Notepad, then press any key here to start the application.
  pause >nul
)

if not exist "%APP_DIR%\logs" mkdir "%APP_DIR%\logs"
start "Almeda Optical" /D "%APP_DIR%" "%APP_EXE%"

echo Waiting for Almeda Optical to start...
for /L %%I in (1,1,45) do (
  powershell -NoProfile -Command "try { $response = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8080/' -TimeoutSec 2; if ($response.StatusCode -eq 200) { exit 0 } } catch { }; exit 1" >nul 2>&1
  if not errorlevel 1 (
    start "" "http://127.0.0.1:8080/"
    exit /b 0
  )
  timeout /t 2 /nobreak >nul
)

echo ERROR: The app did not become available on port 8080.
echo Check that XAMPP MySQL is running and that .env has the correct database name and credentials.
echo Recent application log:
if exist "%APP_LOG%" powershell -NoProfile -Command "Get-Content -LiteralPath $env:APP_LOG -Tail 40"
if not exist "%APP_LOG%" echo No application log was created. Check the packaged app files and Windows Event Viewer.
pause
exit /b 1
