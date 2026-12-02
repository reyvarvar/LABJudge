@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "compiler=javac"
if defined JAVA_HOME set "compiler=%JAVA_HOME%\bin\javac.exe"
if exist "out\classes" rmdir /s /q "out\classes"
if exist "out\classes" goto fail
mkdir "out\classes" || goto fail
setlocal EnableDelayedExpansion
(
    for /r src %%F in (*.java) do (
        set "source=%%~fF"
        echo "!source:\=/!"
    )
) > "out\sources.args"
endlocal
"%compiler%" --release 17 -encoding UTF-8 -d "out\classes" @out/sources.args
set "result=%errorlevel%"
popd
exit /b %result%
:fail
popd
exit /b 1
