@echo off
setlocal
call "%~dp0run.bat" %*
set "result=%errorlevel%"
if not "%result%"=="0" (
    echo.
    echo LabJudge Pro could not start. See the error above.
    pause
)
exit /b %result%
