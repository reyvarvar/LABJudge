@echo off
setlocal
pushd "%~dp0" || exit /b 1
call build.bat || goto fail
set "compiler=javac"
set "runtime=java"
if defined JAVA_HOME set "compiler=%JAVA_HOME%\bin\javac.exe"
if defined JAVA_HOME set "runtime=%JAVA_HOME%\bin\java.exe"
if not exist "out\tests" mkdir "out\tests"
"%compiler%" --release 17 -encoding UTF-8 -cp "out\classes" -d "out\tests" "tests\EngineTests.java" || goto fail
"%runtime%" -ea -Djava.awt.headless=true -cp "out\classes;out\tests" labjudge.EngineTests
set "result=%errorlevel%"
popd
exit /b %result%
:fail
popd
exit /b 1
