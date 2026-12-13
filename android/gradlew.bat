@echo off
REM SPDX-License-Identifier: GPL-3.0-only
setlocal
node "%~dp0..\tools\gradle.mjs" %*
exit /b %ERRORLEVEL%
