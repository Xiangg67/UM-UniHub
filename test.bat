@echo off
rem ------------------------------------------------------------
rem  UniHub - compile and run the self-tests (no JUnit needed).
rem ------------------------------------------------------------
cd /d "%~dp0"
if not exist out mkdir out
javac --release 17 -encoding UTF-8 -d out -sourcepath "src;test" test\unihub\test\SelfTest.java
if errorlevel 1 exit /b 1
java -cp "out;lib\*" unihub.test.SelfTest
