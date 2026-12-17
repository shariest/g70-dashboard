#!/bin/bash
# 제네시스 G70 계기판 진단 기록 — 리눅스. install.sh 를 --diag 로 실행한다(읽기만, 설치·변경 없음).
exec bash "$(dirname "$0")/install.sh" --diag "$@"
