@echo off
setlocal EnableExtensions EnableDelayedExpansion
set "ROOT=%~dp0"
set "DIST=%ROOT%dist"
set "INPUT=%DIST%\windows-input"
set "CLASSES=%DIST%\windows-classes"
set "IMAGE=%DIST%\windows\Planetarium"
set "ZIP=%DIST%\Planetarium-windows-x64.zip"
set "FFZIP=%ROOT%tools\ffmpeg\vendor\ffmpeg-9.1-essentials_build.zip"
set "FFURL=https://www.gyan.dev/ffmpeg/builds/packages/ffmpeg-9.1-essentials_build.zip"
set "SQLITE=%ROOT%java\lib\sqlite-jdbc-3.55.0.0.jar"
cd /d "%ROOT%"

set "JPACKAGE=jpackage"
set "JAVAC=javac"
set "JAR=jar"
if defined JAVA_HOME (
  if exist "%JAVA_HOME%\bin\jpackage.exe" set "JPACKAGE=%JAVA_HOME%\bin\jpackage.exe"
  if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC=%JAVA_HOME%\bin\javac.exe"
  if exist "%JAVA_HOME%\bin\jar.exe" set "JAR=%JAVA_HOME%\bin\jar.exe"
)
if not defined JAVA_HOME for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-21*") do if exist "%%~D\bin\jpackage.exe" (
  set "JPACKAGE=%%~D\bin\jpackage.exe"
  set "JAVAC=%%~D\bin\javac.exe"
  set "JAR=%%~D\bin\jar.exe"
)
"%JPACKAGE%" --version >nul 2>&1
if errorlevel 1 (
  echo ERROR: JDK 21 or newer is required on the build computer.
  echo Set JAVA_HOME or add the JDK bin folder to PATH.
  pause
  exit /b 1
)
set "JDK_MAJOR="
for /f "tokens=1 delims=." %%V in ('"%JPACKAGE%" --version 2^>nul') do set "JDK_MAJOR=%%V"
if not defined JDK_MAJOR (
  echo ERROR: Could not read the installed JDK version.
  pause
  exit /b 1
)
if %JDK_MAJOR% LSS 21 (
  echo ERROR: JDK 21 or newer is required. Found JDK %JDK_MAJOR%.
  pause
  exit /b 1
)

if exist "%IMAGE%" (
  echo ERROR: Existing image found at "%IMAGE%".
  echo Move or rename the existing image before rebuilding.
  pause
  exit /b 1
)
if exist "%INPUT%" (
  echo ERROR: Existing build input found at "%INPUT%".
  echo Move or rename the existing dist folder before rebuilding.
  pause
  exit /b 1
)
if exist "%CLASSES%" (
  echo ERROR: Existing build classes found at "%CLASSES%".
  echo Move or rename the existing dist folder before rebuilding.
  pause
  exit /b 1
)
if not exist "%SQLITE%" (
  echo ERROR: SQLite JDBC dependency is missing: "%SQLITE%"
  pause
  exit /b 1
)

if not exist "%ROOT%tools\ffmpeg\vendor" mkdir "%ROOT%tools\ffmpeg\vendor"
if defined FFURL (
  echo Checking or downloading the pinned FFmpeg 9.1 essentials build (about 113 MB).
  powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%ROOT%tools\packaging\download-ffmpeg.ps1" -Url "%FFURL%" -Archive "%FFZIP%"
  if errorlevel 1 (
    echo ERROR: FFmpeg download or SHA-256 verification failed. Rerun the build to retry.
    pause
    exit /b 1
  )
)

mkdir "%INPUT%"
mkdir "%CLASSES%"
set "SOURCES="
for %%F in ("%ROOT%java\src\planetarium\*.java") do set "SOURCES=!SOURCES! "%%~fF""
"%JAVAC%" -encoding UTF-8 -cp "%SQLITE%" -d "%CLASSES%" !SOURCES!
if errorlevel 1 (
  echo ERROR: Java source compilation failed.
  pause
  exit /b 1
)

set "FFZIP=%FFZIP%"
set "CLASSES=%CLASSES%"
set "SQLITE=%SQLITE%"
set "INPUT=%INPUT%"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%ROOT%tools\packaging\prepare-windows-image.ps1" -FfmpegArchive "%FFZIP%" -ClassesDirectory "%CLASSES%" -SqliteJar "%SQLITE%" -InputDirectory "%INPUT%"
if errorlevel 1 (
  echo ERROR: Dependency verification or staging failed.
  pause
  exit /b 1
)
"%JAR%" --create --file "%INPUT%\Planetarium.jar" --main-class planetarium.App -C "%CLASSES%" .
if errorlevel 1 (
  echo ERROR: Could not create the self-contained application JAR.
  pause
  exit /b 1
)

"%JPACKAGE%" --type app-image --input "%INPUT%" --main-jar Planetarium.jar --main-class planetarium.App --name Planetarium --app-version 1.0.0 --dest "%DIST%\windows" --description "Planetarium media package validator"
if errorlevel 1 (
  echo ERROR: jpackage failed. See the JDK messages above.
  pause
  exit /b 1
)
if not exist "%IMAGE%\Planetarium.exe" (
  echo ERROR: jpackage did not create Planetarium.exe.
  pause
  exit /b 1
)
if not exist "%IMAGE%\app\ffprobe.exe" (
  echo ERROR: Bundled ffprobe.exe is missing from the application image.
  pause
  exit /b 1
)
if not exist "%IMAGE%\app\FFMPEG-LICENSE.txt" (
  echo ERROR: FFmpeg license notice is missing from the application image.
  pause
  exit /b 1
)
if not exist "%IMAGE%\app\FFMPEG-BUILD-INFO.txt" (
  echo ERROR: FFmpeg build information is missing from the application image.
  pause
  exit /b 1
)
copy /Y "%ROOT%tools\packaging\README-PORTABLE.txt" "%IMAGE%\README.txt" >nul
if errorlevel 1 (
  echo ERROR: Could not copy the portable README into the image.
  pause
  exit /b 1
)
"%IMAGE%\app\ffprobe.exe" -version
if errorlevel 1 (
  echo ERROR: The bundled ffprobe executable did not run.
  pause
  exit /b 1
)
set "IMAGE=%IMAGE%"
set "ZIP=%ZIP%"
powershell.exe -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; Compress-Archive -Path (Join-Path $env:IMAGE '*') -DestinationPath $env:ZIP -CompressionLevel Optimal -Force"
if errorlevel 1 (
  echo ERROR: Could not create the portable ZIP.
  pause
  exit /b 1
)
echo.
echo Portable Windows image created:
echo %IMAGE%\Planetarium.exe
echo Release archive:
echo %ZIP%
echo The image includes Java runtime and ffprobe; end users install neither.
echo Upload the ZIP as a GitHub Release asset, not as loose files in Git.
pause
