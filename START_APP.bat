@echo off
setlocal
set "APP=%~dp0dist\windows\Planetarium\Planetarium.exe"
if not exist "%APP%" (
  echo The portable app is not built yet.
  echo Double-click BUILD_WINDOWS_APP.bat first.
  pause
  exit /b 1
)
start "" "%APP%"
