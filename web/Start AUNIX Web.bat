@echo off
title AUNIX Web Server
cd /d "%~dp0"
echo Starting AUNIX Web Server on http://127.0.0.1:4173 ...
start "" "http://127.0.0.1:4173"
node "%~dp0aunix_server.mjs"
pause
