@echo off
setlocal
cd /d "%~dp0"
call build.bat
if errorlevel 1 exit /b 1
javac -encoding UTF-8 -cp "out;lib\sqlite-jdbc-3.55.0.0.jar" -d out test\planetarium\*.java
if errorlevel 1 exit /b 1
java -Djava.awt.headless=true -cp "out;lib\sqlite-jdbc-3.55.0.0.jar" planetarium.SelfTest
if errorlevel 1 exit /b 1
set "DB=%TEMP%\planetarium-test-%RANDOM%.sqlite"
java -Djava.awt.headless=true -Dplanetarium.db="%DB%" -cp "out;lib\sqlite-jdbc-3.55.0.0.jar" planetarium.DesktopSelfTest
if errorlevel 1 exit /b 1
java -Djava.awt.headless=true -cp "out;lib\sqlite-jdbc-3.55.0.0.jar" planetarium.SamplePackageSelfTest ..\test-data\valid_package ..\test-data\invalid_checksum ..\test-data\missing_manifest ..\test-data\malformed_manifest ..\test-data\missing_manifest_entry
