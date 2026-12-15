@echo off
setlocal
cd /d "%~dp0"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
if not exist out mkdir out
javac -encoding UTF-8 -cp "lib\sqlite-jdbc-3.55.0.0.jar" -d out src\planetarium\*.java
if errorlevel 1 exit /b 1
