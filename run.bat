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

if defined JAVA_HOME (
    set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
) else (
    set "JAVA_CMD=java"
)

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
    echo Please install Maven or run Main.java from IntelliJ IDEA.
    exit /b 1
)

call "%MVN_CMD%" -q compile dependency:build-classpath -Dmdep.outputFile=target\classpath.txt <nul
if errorlevel 1 exit /b %ERRORLEVEL%

set "DEP_CP="
for /f "usebackq delims=" %%C in ("target\classpath.txt") do set "DEP_CP=%%C"

"%JAVA_CMD%" --enable-native-access=ALL-UNNAMED -cp "target\classes;%DEP_CP%" com.restaurant.inventory.Main %*
exit /b %ERRORLEVEL%
