@echo off
setlocal
rem Convenience launcher for this user's installed Gradle 9.6.1.
rem This is not the standard self-downloading Gradle Wrapper.
set "GRADLE_BAT=%USERPROFILE%\Downloads\gradle-9.6.1-bin\gradle-9.6.1\bin\gradle.bat"
if exist "%GRADLE_BAT%" goto run
where gradle.bat >nul 2>nul
if not errorlevel 1 (
  gradle.bat %*
  exit /b %ERRORLEVEL%
)
echo Gradle 9.6.1 niet gevonden.
echo Verwacht bestand: "%GRADLE_BAT%"
echo Controleer of Gradle is uitgepakt op die locatie.
exit /b 1
:run
call "%GRADLE_BAT%" %*
exit /b %ERRORLEVEL%
