@echo off
setlocal
call "%~dp0build.bat" || exit /b 1
set "runtime=java"
if defined JAVA_HOME set "runtime=%JAVA_HOME%\bin\java.exe"
"%runtime%" -ea -cp "%~dp0out\classes" labjudge.LabJudge %*
exit /b %errorlevel%
