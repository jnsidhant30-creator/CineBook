@echo off
echo Starting CineBook Packaging Process...

echo [1/4] Cleaning and Building Project...
call mvn clean package -Dmaven.test.skip=true
if %errorlevel% neq 0 (
    echo Maven build failed.
    exit /b %errorlevel%
)

echo [2/4] Preparing Input Directory...
if exist build_input rmdir /s /q build_input
mkdir build_input
copy target\MovieTicketManagementSystem-1.0-SNAPSHOT.jar build_input\
xcopy target\lib build_input\lib\ /E /I /Q

echo [3/4] Checking WiX for Windows EXE Installer...
where.exe candle.exe >nul 2>&1
if %errorlevel% equ 0 (
    echo WiX found. Building Windows EXE Installer...
    jpackage ^
      --type exe ^
      --name CineBook ^
      --app-version 1.0.0 ^
      --vendor CineBook ^
      --description "CineBook Movie Ticket Management System" ^
      --icon src\main\resources\cinebook.ico ^
      --dest dist ^
      --input build_input ^
      --main-jar MovieTicketManagementSystem-1.0-SNAPSHOT.jar ^
      --main-class com.movieticket.Main ^
      --win-shortcut ^
      --win-menu
) else (
    echo WiX Toolset not found in PATH; skipping installer and generating the application package.
)

echo [4/4] Running jpackage for Application Package (CineBook-App)...
if not exist dist mkdir dist
if exist dist\CineBook-App rmdir /s /q dist\CineBook-App
jpackage ^
  --type app-image ^
  --name CineBook-App ^
  --app-version 1.0.0 ^
  --vendor CineBook ^
  --description "CineBook Movie Ticket Management System" ^
  --icon src\main\resources\cinebook.ico ^
  --dest dist ^
  --input build_input ^
  --main-jar MovieTicketManagementSystem-1.0-SNAPSHOT.jar ^
  --main-class com.movieticket.Main

if %errorlevel% neq 0 (
    echo jpackage packaging failed.
    exit /b %errorlevel%
)

echo Packaging Complete! Latest application package available at: dist\CineBook-App\CineBook-App.exe
