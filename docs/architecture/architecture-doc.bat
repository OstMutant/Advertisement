@echo off
REM ---------------------------------------------------------------------------
REM Description: Windows entry point -- delegates to architecture-doc.sh (this file's own
REM   sibling) via WSL. All real logic (the containerized generation pipeline) lives there now --
REM   this file only forwards flags, it never invokes generate-architecture-model.sh or any other
REM   sub-script directly.
REM Usage: same as architecture-doc.sh.
REM Uses: WSL (wsl --cd + bash -l against this file's own sibling architecture-doc.sh).
REM Env: same as architecture-doc.sh.
REM Input: same as architecture-doc.sh.
REM Outputs: same as architecture-doc.sh.
REM Returns: same as architecture-doc.sh.
REM ---------------------------------------------------------------------------

REM `wsl --cd` translates the Windows path in one step, avoiding Docker Desktop's bind-mount proxy path.

wsl --cd "%~dp0" bash -l architecture-doc.sh %*
