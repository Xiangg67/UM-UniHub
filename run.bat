@echo off
rem ------------------------------------------------------------
rem  UniHub - compile and run without an IDE.
rem  Needs JDK 17 or newer (javac and java on PATH).
rem  Options: --no-browser  --no-console
rem ------------------------------------------------------------
cd /d "%~dp0"
if not exist out mkdir out
echo Compiling UniHub...
javac --release 17 -encoding UTF-8 -d out -sourcepath src src\unihub\Main.java
if errorlevel 1 (
    echo.
    echo Build failed. See the errors above.
    pause
    exit /b 1
)
java --enable-native-access=ALL-UNNAMED -cp "out;lib\*" unihub.Main %*
