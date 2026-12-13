@echo off
setlocal
set "INSTALL_DIR=%LOCALAPPDATA%\ROMS Print Agent"

taskkill /F /IM "ROMS Print Agent.exe" >nul 2>&1
reg delete "HKCU\Software\Microsoft\Windows\CurrentVersion\Run" /v ROMSPrintAgent /f >nul 2>&1
reg delete "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ROMSPrintAgent" /f >nul 2>&1

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "Remove-Item ([Environment]::GetFolderPath('Desktop') + '\ROMS Print Agent.lnk') -Force -ErrorAction SilentlyContinue; " ^
  "$smDir = Join-Path ([Environment]::GetFolderPath('Programs')) 'ROMS Print Agent'; " ^
  "Remove-Item $smDir -Recurse -Force -ErrorAction SilentlyContinue; " ^
  "Remove-Item (Join-Path $env:APPDATA 'ROMS Print Agent') -Recurse -Force -ErrorAction SilentlyContinue; " ^
  "Add-Type -AssemblyName System.Windows.Forms; " ^
  "[System.Windows.Forms.MessageBox]::Show('Đã gỡ cài đặt ROMS Print Agent khỏi máy tính.', 'ROMS Print Agent', 'OK', 'Information') | Out-Null"

start "" /b cmd /c "timeout /t 2 >nul & rmdir /s /q \"%INSTALL_DIR%\""
endlocal
