@echo off
setlocal
cd /d "%~dp0"
if not defined CATALINA_HOME exit /b 1
robocopy "target\shared-libs" "%CATALINA_HOME%\lib" /XC /XN /XO
copy -Y server\target\launcher.war "%CATALINA_HOME%\webapps\ROOT.war"
if errorlevel 1 exit /b 1

