@echo off
setlocal
pushd "%~dp0" || exit /b 1
call build.bat || goto fail
set "compiler=javac"
set "runtime=java"
if defined JAVA_HOME set "compiler=%JAVA_HOME%\bin\javac.exe"
if defined JAVA_HOME set "runtime=%JAVA_HOME%\bin\java.exe"
if exist "out\tests" rmdir /s /q "out\tests"
if exist "out\tests" goto fail
mkdir "out\tests" || goto fail
"%compiler%" --release 17 -encoding UTF-8 -cp "out\classes" -d "out\tests" "tests\EngineTests.java" || goto fail
"%runtime%" -ea -Djava.awt.headless=true -cp "out\classes;out\tests" labjudge.EngineTests
set "result=%errorlevel%"
popd
exit /b %result%
:fail
popd
exit /b 1
