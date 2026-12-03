@echo off
setlocal

set "ROOT=%~dp0.."
for %%I in ("%ROOT%") do set "ROOT=%%~fI"
pushd "%ROOT%"

where jpackage >nul 2>nul
if errorlevel 1 (
  echo ERROR: jpackage was not found. Install a full JDK 17 or 21 and add its bin folder to PATH.
  popd
  exit /b 1
)

for /f "tokens=3" %%I in ('java -version 2^>^&1 ^| findstr /i "version"') do set "JAVA_VERSION=%%~I"
if not defined JAVA_VERSION (
  echo ERROR: Could not determine the Java version on PATH.
  popd
  exit /b 1
)
set "JAVA_VERSION=%JAVA_VERSION:"=%"
for /f "tokens=1 delims=." %%I in ("%JAVA_VERSION%") do set "JAVA_MAJOR=%%I"
if not "%JAVA_MAJOR%"=="17" if not "%JAVA_MAJOR%"=="21" (
  echo ERROR: Use JDK 17 or 21 on PATH. The backend test libraries do not support the current Java version.
  popd
  exit /b 1
)

where npm >nul 2>nul
if errorlevel 1 (
  echo ERROR: Node.js and npm are required on the build computer.
  popd
  exit /b 1
)

for /f %%I in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd-HHmmss"') do set "BUILD_ID=%%I"
if not defined BUILD_ID (
  echo ERROR: Could not create a unique package output folder.
  popd
  exit /b 1
)

set "PACKAGE_BUILD=%ROOT%\build\windows-package-%BUILD_ID%"
set "PACKAGE_INPUT=%PACKAGE_BUILD%\input"
set "PACKAGE_OUTPUT=%ROOT%\distribution\windows-%BUILD_ID%"
set "JAR_NAME=almeda-optical-backend-0.0.1-SNAPSHOT.jar"

if not exist node_modules (
  echo Installing frontend dependencies...
  call npm ci
  if errorlevel 1 (
    popd
    exit /b 1
  )
)

echo Building frontend...
call npm run build
if errorlevel 1 (
  popd
  exit /b 1
)

echo Testing and building the backend...
call backend\mvnw.cmd -f backend\pom.xml -Dbuild.output.directory=../build/windows-package-%BUILD_ID%/backend-target clean package
if errorlevel 1 (
  popd
  exit /b 1
)

if not exist "%PACKAGE_INPUT%" mkdir "%PACKAGE_INPUT%"
if errorlevel 1 (
  echo ERROR: Could not create the package staging folder.
  popd
  exit /b 1
)

if not exist "%PACKAGE_OUTPUT%" mkdir "%PACKAGE_OUTPUT%"
if errorlevel 1 (
  echo ERROR: Could not create the package output folder.
  popd
  exit /b 1
)

copy /y "build\windows-package-%BUILD_ID%\backend-target\%JAR_NAME%" "%PACKAGE_INPUT%\%JAR_NAME%" >nul
if errorlevel 1 (
  echo ERROR: The backend JAR was not created.
  popd
  exit /b 1
)

echo Creating a portable Windows application image with a bundled Java runtime...
jpackage ^
  --type app-image ^
  --name AlmedaOptical ^
  --app-version 1.0.0 ^
  --description "Almeda Optical management system" ^
  --vendor "Almeda Optical" ^
  --dest "%PACKAGE_OUTPUT%" ^
  --input "%PACKAGE_INPUT%" ^
  --main-jar "%JAR_NAME%" ^
  --main-class org.springframework.boot.loader.JarLauncher ^
  --arguments "--spring.profiles.active=demo"
if errorlevel 1 (
  echo ERROR: jpackage could not create the Windows application image.
  popd
  exit /b 1
)

if not exist "%PACKAGE_OUTPUT%\AlmedaOptical\AlmedaOptical.exe" (
  echo ERROR: jpackage completed but the application image is missing.
  popd
  exit /b 1
)

copy /y "scripts\start-demo.cmd" "%PACKAGE_OUTPUT%\Start Almeda Optical.cmd" >nul
if errorlevel 1 (
  echo ERROR: Could not copy the demo launcher.
  popd
  exit /b 1
)

copy /y "scripts\stop-demo.cmd" "%PACKAGE_OUTPUT%\Stop Almeda Optical.cmd" >nul
if errorlevel 1 (
  echo ERROR: Could not copy the app shutdown launcher.
  popd
  exit /b 1
)

copy /y "scripts\stop-demo.ps1" "%PACKAGE_OUTPUT%\stop-demo.ps1" >nul
if errorlevel 1 (
  echo ERROR: Could not copy the app shutdown script.
  popd
  exit /b 1
)

copy /y ".env.example" "%PACKAGE_OUTPUT%\AlmedaOptical\.env.example" >nul
if errorlevel 1 (
  echo ERROR: Could not copy the database configuration template.
  popd
  exit /b 1
)

copy /y "docs\demo-package.md" "%PACKAGE_OUTPUT%\README-demo.md" >nul
if errorlevel 1 (
  echo ERROR: Could not copy the demo setup guide.
  popd
  exit /b 1
)

echo.
echo Package created: %PACKAGE_OUTPUT%
echo Copy that entire folder to the demo computer. Follow README-demo.md before launching.
popd
exit /b 0
