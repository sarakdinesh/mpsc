#!/usr/bin/env bash
# Clones the IR datasets at the exact revisions the catalog was built from.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p work && cd work

fetch() { # name url revision depth-flag
  if [ ! -d "$1/.git" ]; then
    git clone --no-checkout ${4:-} "$2" "$1"
  fi
  git -C "$1" fetch ${4:-} origin "$3"
  git -C "$1" checkout --quiet "$3"
}

fetch smartir https://github.com/smartHomeHub/SmartIR.git cab2eae59134f5248d26e1043d5cacd5196ecdd1 --depth=1
fetch infrared-protocols https://github.com/home-assistant-libs/infrared-protocols.git 4c8ca2e923247acdb0e2f75127fee074b356bf6e --depth=1
# Full history is needed to tell which files were contributed under CC0.
fetch flipper-irdb https://github.com/Lucaslhm/Flipper-IRDB.git 677dcea60a8bcfb4071062bbb6bf518768505628
if [ "${1:-}" = "--with-irdb" ]; then
  fetch irdb https://github.com/probonopd/irdb.git 3d8325f2e32d3a392220c02ebc1ada29fb03b3e6 --depth=1
fi
