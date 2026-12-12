@echo off
chcp 65001 >nul
cd /d "%~dp0"
title 운동 기록 서버
echo 서버를 시작합니다. 이 창을 닫으면 서버가 꺼집니다.
node server.js
pause
