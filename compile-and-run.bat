@echo off
echo ============================================================
echo Compiling RentProof Console Application (Java ^& JDBC)
echo ============================================================

if not exist bin mkdir bin

if exist sources.txt del sources.txt

for /r backend\src\main\java %%F in (*.java) do echo "%%F" >> sources.txt

javac --release 17 -d bin -cp ".;lib/*;backend/src/main/resources" @sources.txt
set COMPILE_STATUS=%ERRORLEVEL%

if exist sources.txt del sources.txt

if %COMPILE_STATUS% NEQ 0 (
    echo [ERROR] Compilation failed.
    pause
    exit /b 1
)

echo.
echo [SUCCESS] Application compiled successfully!
echo.
echo Starting RentProof Console...
echo.

java -cp "bin;lib/*;backend/src/main/resources" com.rentproof.RentProofConsole

pause
