@echo off
chcp 65001 > nul
if not exist out (
    call compile.bat
    if %errorlevel% neq 0 exit /b %errorlevel%
)
java -Dfile.encoding=UTF-8 -cp "out;lib\mysql-connector-j-8.4.0.jar" com.ingredify.Main
