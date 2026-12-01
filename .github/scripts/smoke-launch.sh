#!/usr/bin/env bash
# Starts Ancient Seas with the given command and checks that it really runs: the process stays alive, the log
# says it started, and the data folder is created with its seed files in the user's folder for this system
# (redirected to a temporary folder). Then it stops the game. The working directory has no ./data, as when an
# installed package or a double-clicked JAR runs.
# Usage: smoke-launch.sh <description> <command> [arguments...]
set -euo pipefail

description=$1
shift
home="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/smoke-$(date +%s)-$RANDOM"
mkdir -p "$home"
case "${RUNNER_OS:-$(uname -s)}" in
  Windows)
    export APPDATA
    APPDATA=$(cygpath -w "$home")
    expected="$home/AncientSeas"
    ;;
  macOS | Darwin)
    export JAVA_TOOL_OPTIONS="-Duser.home=$home"
    expected="$home/Library/Application Support/AncientSeas"
    ;;
  *)
    export JAVA_TOOL_OPTIONS="-Duser.home=$home"
    unset XDG_DATA_HOME
    expected="$home/.local/share/ancient-seas"
    ;;
esac
cd "$home"

"$@" > "$home/output.txt" 2>&1 &
pid=$!
stop() {
  if [ "${RUNNER_OS:-}" = "Windows" ] && [ -r "/proc/$pid/winpid" ]; then
    # Git Bash numbers processes its own way; taskkill needs the Windows process id.
    taskkill //F //T //PID "$(cat "/proc/$pid/winpid")" > /dev/null 2>&1 || true
  fi
  kill "$pid" 2> /dev/null || true
}
trap stop EXIT

started=false
for _ in $(seq 1 90); do
  if [ -f "$expected/ancient-seas.log" ] && grep -q "Main window opened" "$expected/ancient-seas.log"; then
    started=true
    break
  fi
  if ! kill -0 "$pid" 2> /dev/null; then break; fi
  sleep 1
done
if [ "$started" != true ]; then
  echo "::error::$description no arrancó: el registro de $expected no indica que se abriera la ventana principal"
  cat "$home/output.txt" || true
  exit 1
fi
for file in species.csv settings.properties; do
  test -s "$expected/$file" || { echo "::error::$description no creó $file en la carpeta de datos"; exit 1; }
done
test -d "$expected/saves" && test -d "$expected/exports" || { echo "::error::$description no creó saves/ y exports/"; exit 1; }
# The game must still be running a few seconds later: a window that opens and dies is not a successful start.
sleep 5
if ! kill -0 "$pid" 2> /dev/null; then
  echo "::error::$description se cerró después de arrancar"
  cat "$home/output.txt" || true
  exit 1
fi
echo "$description: arrancó, sigue en ejecución y creó sus datos en $expected"
