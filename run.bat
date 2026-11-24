@echo off
REM Compile and run BidMatrix on Windows (run from this folder, after putting the MySQL driver jar in lib\)
if not exist out mkdir out
powershell -NoProfile -Command "[System.IO.File]::WriteAllLines('sources.txt', (Get-ChildItem -Path src -Recurse -Filter *.java | ForEach-Object { '\"' + $_.FullName.Replace('\', '/') + '\"' }))"
javac -encoding UTF-8 -cp "lib/*" -d out @sources.txt
if errorlevel 1 (echo Compilation failed & pause & exit /b 1)
java -cp "out;lib/*" com.BidMatrix.Main
pause
