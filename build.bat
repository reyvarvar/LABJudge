@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "compiler=javac"
if defined JAVA_HOME set "compiler=%JAVA_HOME%\bin\javac.exe"
if not exist "out\classes" mkdir "out\classes"
(for %%F in (src\labjudge\*.java) do @echo "src/labjudge/%%~nxF") > "out\sources.args"
"%compiler%" --release 17 -encoding UTF-8 -d "out\classes" @out/sources.args
set "result=%errorlevel%"
popd
exit /b %result%
