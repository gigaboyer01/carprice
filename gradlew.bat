@echo off
where gradle >nul 2>&1
if %errorlevel%==0 (
  gradle %*
  exit /b %errorlevel%
)
echo Gradle 8.9 is not installed. Open the project in Android Studio or install Gradle 8.9.
exit /b 1
