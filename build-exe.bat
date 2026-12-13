@echo off
setlocal
taskkill /F /IM "ROMS Print Agent.exe" >nul 2>&1
echo === Building ROMS Print Agent JAR ===
where mvn >nul 2>nul
if %errorlevel%==0 (
    call mvn -q package -DskipTests
) else (
    call ..\roms-backend\mvnw.cmd -q package -DskipTests
)
if errorlevel 1 (
    echo Build JAR failed!
    exit /b 1
)

echo === Packaging Windows App Image ===
taskkill /F /IM "ROMS Print Agent.exe" >nul 2>&1
if exist dist rmdir /s /q dist
if exist target\jpackage-input rmdir /s /q target\jpackage-input
set "APP_OUT=target\app-image-out"
if exist "%APP_OUT%" rmdir /s /q "%APP_OUT%"
mkdir target\jpackage-input
copy /Y target\roms-print-agent.jar target\jpackage-input\roms-print-agent.jar >nul

jpackage ^
  --type app-image ^
  --name "ROMS Print Agent" ^
  --input target\jpackage-input ^
  --main-jar roms-print-agent.jar ^
  --dest "%APP_OUT%" ^
  --java-options "-Djava.awt.headless=false -Xms8m -Xmx48m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"

if errorlevel 1 (
    echo jpackage failed! Ensure JDK 21+ with jpackage is installed.
    exit /b 1
)

echo === Creating Single-File Windows Installer (ROMS-Print-Agent-Setup.exe) ===
set "STAGE=target\installer-stage"
if exist "%STAGE%" rmdir /s /q "%STAGE%"
mkdir "%STAGE%"
if not exist dist mkdir dist

tar -a -c -f "%STAGE%\ROMSPrintAgent.zip" -C "%APP_OUT%\ROMS Print Agent" .

"C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe" /nologo /target:winexe ^
  /reference:System.Windows.Forms.dll ^
  /reference:System.Drawing.dll ^
  /out:"dist\ROMS-Print-Agent-Setup.exe" ^
  /resource:"%STAGE%\ROMSPrintAgent.zip",ROMSPrintAgent.zip ^
  /resource:"installer\install.cmd",install.cmd ^
  /resource:"installer\uninstall.cmd",uninstall.cmd ^
  "installer\Setup.cs"
if errorlevel 1 (
    echo csc.exe failed!
    exit /b 1
)

echo.
echo === Done! ===
echo Single-file Windows installer: dist\ROMS-Print-Agent-Setup.exe
endlocal
