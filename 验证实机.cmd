@echo off
REM 双击即可运行实机验证（绕过 PowerShell 执行策略限制）
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0verify_runtime.ps1" %*
pause
