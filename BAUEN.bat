@echo off
cd /d "%~dp0"
call gradlew.bat build
if errorlevel 1 (echo FEHLER - bitte den Text oben an Claude schicken) else (explorer build\libs)
pause
