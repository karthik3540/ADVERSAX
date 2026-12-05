@echo off
setlocal
pushd "%~dp0"
call mvnw.cmd -q verify
if errorlevel 1 exit /b 1
if "%~1"=="" (
    java -jar target\adversax-1.0.0.jar tournament config\tournament.properties
    exit /b
)
if "%~1"=="tournament" (
    java -jar target\adversax-1.0.0.jar %*
    exit /b
)
java -jar target\adversax-1.0.0.jar config\sample.properties %*
exit /b %errorlevel%
