@echo off
setlocal
set "INSTALL_DIR=%LOCALAPPDATA%\ROMS Print Agent"
set "CREATE_DESKTOP=%~1"
if "%CREATE_DESKTOP%"=="" set "CREATE_DESKTOP=1"

taskkill /F /IM "ROMS Print Agent.exe" >nul 2>&1

if not exist "%INSTALL_DIR%" mkdir "%INSTALL_DIR%"
tar -xf "%~dp0ROMSPrintAgent.zip" -C "%INSTALL_DIR%"
copy /Y "%~dp0uninstall.cmd" "%INSTALL_DIR%\uninstall.cmd" >nul

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ws = New-Object -ComObject WScript.Shell; " ^
  "$exe = '%INSTALL_DIR%\ROMS Print Agent.exe'; " ^
  "if ('%CREATE_DESKTOP%' -eq '1') { " ^
  "  $lnk1 = $ws.CreateShortcut([Environment]::GetFolderPath('Desktop') + '\ROMS Print Agent.lnk'); " ^
  "  $lnk1.TargetPath = $exe; $lnk1.WorkingDirectory = '%INSTALL_DIR%'; $lnk1.Save(); " ^
  "} " ^
  "$smDir = Join-Path ([Environment]::GetFolderPath('Programs')) 'ROMS Print Agent'; " ^
  "if (-not (Test-Path $smDir)) { New-Item -ItemType Directory -Path $smDir -Force | Out-Null }; " ^
  "$lnk2 = $ws.CreateShortcut((Join-Path $smDir 'ROMS Print Agent.lnk')); " ^
  "$lnk2.TargetPath = $exe; $lnk2.WorkingDirectory = '%INSTALL_DIR%'; $lnk2.Save(); " ^
  "$lnk3 = $ws.CreateShortcut((Join-Path $smDir 'Gỡ cài đặt ROMS Print Agent.lnk')); " ^
  "$lnk3.TargetPath = 'cmd.exe'; $lnk3.Arguments = '/c \"\"%INSTALL_DIR%\uninstall.cmd\"\"'; $lnk3.WorkingDirectory = '%TEMP%'; $lnk3.Save()"

reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v DisplayName /t REG_SZ /d "ROMS Print Agent" /f >nul
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v DisplayVersion /t REG_SZ /d "1.0.0" /f >nul
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v Publisher /t REG_SZ /d "ROMS" /f >nul
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v DisplayIcon /t REG_SZ /d "%INSTALL_DIR%\ROMS Print Agent.exe" /f >nul
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v InstallLocation /t REG_SZ /d "%INSTALL_DIR%" /f >nul
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v UninstallString /t REG_SZ /d "cmd.exe /c \"\"%INSTALL_DIR%\uninstall.cmd\"\"" /f >nul
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v NoModify /t REG_DWORD /d 1 /f >nul
reg add "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /v NoRepair /t REG_DWORD /d 1 /f >nul

endlocal
