@echo off
setlocal

if not defined JAVA_HOME (
    where java >nul 2>&1
    if errorlevel 1 (
        if exist "%USERPROFILE%\.jdks" (
            for /d %%D in ("%USERPROFILE%\.jdks\*") do (
                if exist "%%~fD\bin\java.exe" (
                    set "JAVA_HOME=%%~fD"
                    goto :found_java
                )
            )
        )
    )
)
:found_java

set "MVN_CMD="
where mvn >nul 2>&1
if not errorlevel 1 (
    for /f "delims=" %%M in ('where mvn') do (
        set "MVN_CMD=%%M"
        goto :found_mvn
    )
)

for /d %%I in ("%ProgramFiles%\JetBrains\IntelliJ IDEA*" "%LOCALAPPDATA%\Programs\IntelliJ IDEA*") do (
    if exist "%%~fI\plugins\maven-plugin\lib\maven3\bin\mvn.cmd" (
        set "MVN_CMD=%%~fI\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
        goto :found_mvn
    )
    if exist "%%~fI\plugins\maven\lib\maven3\bin\mvn.cmd" (
        set "MVN_CMD=%%~fI\plugins\maven\lib\maven3\bin\mvn.cmd"
        goto :found_mvn
    )
)

:found_mvn
if not defined MVN_CMD (
    echo Could not find Maven on PATH or in IntelliJ IDEA installation.
    echo Please install Maven or run the tests from IntelliJ's Maven tool window.
    exit /b 1
)

call "%MVN_CMD%" clean test %*
exit /b %ERRORLEVEL%
