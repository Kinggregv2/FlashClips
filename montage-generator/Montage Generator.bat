@echo off
rem Starts the Montage Generator (opens in your browser). Lives in the Minecraft instance folder.
cd /d "%~dp0"
set "FB="
for %%f in ("mods\Flashback-*.jar") do set "FB=%%~ff"
if not defined FB (
  echo Flashback was not found in the mods folder. The montage generator uses its video libraries.
  pause
  exit /b 1
)
set "EXTRA="
if defined CLIPS_NOBROWSER set "EXTRA=-Dclips.noBrowser=true"
start "Montage Generator" javaw --enable-native-access=ALL-UNNAMED %EXTRA% -cp "%~dp0montage-generator\montage-generator.jar;%FB%" dev.flashclips.montage.Main "%CD%"
