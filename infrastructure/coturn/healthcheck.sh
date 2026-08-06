#!/bin/sh
set -eu

sentinel=/tmp/minduel-turn-allocation-ready
if [ -f "$sentinel" ]; then
  exec turnutils_stunclient -p 3478 172.31.50.11
fi

turnutils_uclient \
  -y \
  -u "$TURN_USERNAME" \
  -w "$TURN_PASSWORD" \
  -p 3478 \
  -n 1 \
  -m 1 \
  172.31.50.11
touch "$sentinel"
