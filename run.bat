@echo off
REM Compile and run BidSphere on Windows (run from this folder, after putting the MySQL driver jar in lib\)
if not exist out mkdir out
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -cp "lib/*" -d out @sources.txt
if errorlevel 1 (echo Compilation failed & pause & exit /b 1)
java -cp "out;lib/*" com.bidsphere.Main
pause
