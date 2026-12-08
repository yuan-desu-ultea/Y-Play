@echo off
title Y Play Web v1.2.0 Server
cd /d "%~dp0"
echo Starting Y Play Web Server on http://127.0.0.1:4173 ...
start "" "http://127.0.0.1:4173"
node "%~dp0yplay_server.mjs"
pause
