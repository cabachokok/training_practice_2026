@echo off
setlocal
cd /d "%~dp0"
call build.bat
if errorlevel 1 (
  echo Build failed. Install JDK 21 and check PATH.
  pause
  exit /b 1
)
java -cp "out;lib\sqlite-jdbc-3.55.0.0.jar" planetarium.App
if errorlevel 1 pause
