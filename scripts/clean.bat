@echo off
REM ---------------------------------------------------------------------------
REM Description: Removes build/test artifacts -- Maven target/ directories, Vaadin-generated
REM   frontend files, and test-report directories (build-and-test/integration-tests/playwright/
REM   sonar/ci). Native cmd.exe deletion (no WSL) -- reliably removes files a WSL `rm` can hit
REM   "Permission denied" on due to the Docker-Desktop-WSL2 bind-mounts quirk (see
REM   .claude/nav/adr-index.md). Each category wipes its whole report folder wholesale, not individual
REM   files inside it -- scripts\build-and-test\reports holds unit/integration/archunit output
REM   together, so --unit and --integration both wipe that same folder in full.
REM Usage: scripts\clean.bat [--build] [--unit] [--integration] [--playwright] [--sonar]
REM   (no flags)     clean everything listed below
REM   --build        Maven target/ dirs (every module) + Vaadin-generated frontend files +
REM                   scripts\ci\reports
REM   --unit         scripts\build-and-test\reports (whole) + scripts\logs\build-and-test (contents)
REM                   + scripts\logs\run-all-tests (whole)
REM   --integration  scripts\build-and-test\reports (whole) + integration-tests\reports +
REM                   scripts\logs\build-and-test (contents) + scripts\logs\integration-tests (contents)
REM                   + scripts\logs\run-all-tests (whole)
REM   --playwright   playwright\pw-report, playwright\screenshots,
REM                   scripts\logs\playwright (contents) + scripts\logs\run-all-tests (whole)
REM   --sonar        scripts\sonar\report + scripts\logs\sonar (contents)
REM   Flags combine -- e.g. `--unit --integration` cleans only those two.
REM Uses: cmd.exe (rmdir/del only, no external tools).
REM Env: None.
REM Input: repo source -- a fixed list of module target/ dirs, frontend-generated paths, and
REM   report directories.
REM Outputs: deletes each listed path if present, printing "Removed <path>" for each one actually
REM   removed. Also creates scripts\logs if missing.
REM Returns: 0 always.
REM ---------------------------------------------------------------------------
setlocal enabledelayedexpansion
cd /d "%~dp0.."

set ROOT=%CD%\

REM scripts\logs\ is the parent of every docker cp destination of the shell scripts; it is created here natively, because docker cp cannot create two missing directory levels at once.
if not exist "%ROOT%scripts\logs" mkdir "%ROOT%scripts\logs"

set DO_BUILD=
set DO_UNIT=
set DO_INTEGRATION=
set DO_PLAYWRIGHT=
set DO_SONAR=
set ANY_FLAG=

:parse
if "%~1"=="" goto afterparse
if /i "%~1"=="--build"       (set DO_BUILD=1&       set ANY_FLAG=1)
if /i "%~1"=="--unit"        (set DO_UNIT=1&        set ANY_FLAG=1)
if /i "%~1"=="--integration" (set DO_INTEGRATION=1& set ANY_FLAG=1)
if /i "%~1"=="--playwright"  (set DO_PLAYWRIGHT=1&  set ANY_FLAG=1)
if /i "%~1"=="--sonar"       (set DO_SONAR=1&       set ANY_FLAG=1)
shift
goto parse
:afterparse

if not defined ANY_FLAG (
    set DO_BUILD=1
    set DO_UNIT=1
    set DO_INTEGRATION=1
    set DO_PLAYWRIGHT=1
    set DO_SONAR=1
)

if defined DO_BUILD (
    echo Cleaning Maven build artifacts...
    for %%d in (
        marketplace-app\target
        platform-commons\target
        attachment-spring-boot-starter\target
        audit-spring-boot-starter\target
        query-lib\target
        user-spring-boot-starter\target
        advertisement-spring-boot-starter\target
        taxon-spring-boot-starter\target
        provider-profile-spring-boot-starter\target
        auth-spring-boot-starter\target
        contact-spring-boot-starter\target
        feedback-spring-boot-starter\target
        promotion-spring-boot-starter\target
        counter-spring-boot-starter\target
        html-sanitizer-lib\target
        marketplace-orchestrator\target
        marketplace-rest-api\target
        marketplace-mcp\target
        integration-tests\target
    ) do (
        if exist "%ROOT%%%d" (
            rmdir /s /q "%ROOT%%%d"
            echo   Removed %%d
        )
    )

    echo Cleaning Vaadin frontend generated files...
    for %%f in (
        marketplace-app\src\main\frontend\generated
        marketplace-app\node_modules
        marketplace-app\package.json
        marketplace-app\package-lock.json
        marketplace-app\tsconfig.json
        marketplace-app\types.d.ts
        marketplace-app\vite.config.ts
        marketplace-app\vite.generated.ts
        marketplace-app\src\main\frontend\index.html
        marketplace-app\src\main\bundles
    ) do (
        if exist "%ROOT%%%f" (
            if exist "%ROOT%%%f\" (
                rmdir /s /q "%ROOT%%%f"
            ) else (
                del /q "%ROOT%%%f"
            )
            echo   Removed %%f
        )
    )

    if exist "%ROOT%scripts\ci\reports" (
        rmdir /s /q "%ROOT%scripts\ci\reports"
        echo   Removed scripts\ci\reports
    )
)

REM scripts\logs\build-and-test and scripts\logs\playwright are filled by a WSL-side docker cp: their contents are deleted, never the folder (see .claude/nav/adr-index.md).
if defined DO_UNIT (
    echo Cleaning build-and-test reports...
    if exist "%ROOT%scripts\build-and-test\reports" (
        rmdir /s /q "%ROOT%scripts\build-and-test\reports"
        echo   Removed scripts\build-and-test\reports
    )
    if exist "%ROOT%scripts\logs\build-and-test" (
        del /s /q "%ROOT%scripts\logs\build-and-test\*.*" >nul 2>&1
        echo   Removed scripts\logs\build-and-test contents
    )
)

if defined DO_INTEGRATION (
    if not defined DO_UNIT (
        echo Cleaning build-and-test reports...
        if exist "%ROOT%scripts\build-and-test\reports" (
            rmdir /s /q "%ROOT%scripts\build-and-test\reports"
            echo   Removed scripts\build-and-test\reports
        )
        if exist "%ROOT%scripts\logs\build-and-test" (
            del /s /q "%ROOT%scripts\logs\build-and-test\*.*" >nul 2>&1
            echo   Removed scripts\logs\build-and-test contents
        )
    )
    if exist "%ROOT%integration-tests\reports" (
        rmdir /s /q "%ROOT%integration-tests\reports"
        echo   Removed integration-tests\reports
    )
    REM scripts\logs\integration-tests is created by integration-tests/run.sh with a plain mkdir, since it runs mvn on the host: its contents are deleted, never the folder.
    if exist "%ROOT%scripts\logs\integration-tests" (
        del /q "%ROOT%scripts\logs\integration-tests\*.*" >nul 2>&1
        echo   Removed scripts\logs\integration-tests contents
    )
)

if defined DO_PLAYWRIGHT (
    echo Cleaning Playwright artifacts...
    for %%d in (playwright\pw-report playwright\screenshots) do (
        if exist "%ROOT%%%d" (
            rmdir /s /q "%ROOT%%%d"
            echo   Removed %%d
        )
    )
    if exist "%ROOT%scripts\logs\playwright" (
        del /q "%ROOT%scripts\logs\playwright\*.*" >nul 2>&1
        echo   Removed scripts\logs\playwright contents
    )
)

REM scripts\logs\run-all-tests is filled by run-all-tests.bat's native copy step and removed whole, once, for any of --unit, --integration and --playwright; its native mkdir recreates it.
if defined DO_UNIT (set CLEAN_RAT=1)
if defined DO_INTEGRATION (set CLEAN_RAT=1)
if defined DO_PLAYWRIGHT (set CLEAN_RAT=1)
if defined CLEAN_RAT (
    if exist "%ROOT%scripts\logs\run-all-tests" (
        rmdir /s /q "%ROOT%scripts\logs\run-all-tests"
        echo   Removed scripts\logs\run-all-tests
    )
)

if defined DO_SONAR (
    echo Cleaning Sonar report...
    if exist "%ROOT%scripts\sonar\report" (
        rmdir /s /q "%ROOT%scripts\sonar\report"
        echo   Removed scripts\sonar\report
    )
    REM scripts\logs\sonar is filled by a WSL-side docker cp: its contents are deleted, never the folder.
    if exist "%ROOT%scripts\logs\sonar" (
        del /q "%ROOT%scripts\logs\sonar\*.*" >nul 2>&1
        echo   Removed scripts\logs\sonar contents
    )
)

echo Done.
endlocal
