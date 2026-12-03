@echo off
setlocal

powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0stop-demo.ps1"
if errorlevel 1 (
  echo ERROR: Could not stop Almeda Optical.
  pause
  exit /b 1
)
