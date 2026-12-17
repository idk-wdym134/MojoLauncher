#!/system/bin/sh
# Run as adb shell, from the extracted client directory; first argument is the
# extracted host directory. No root or system library replacement.
set -eu
[ "$#" -eq 1 ] || { echo "usage: sh run-virpipe-smoke.sh /absolute/host"; exit 2; }
client="$(cd "$(dirname "$0")" && pwd)"
host="$(cd "$1" && pwd)"
work="$(mktemp -d /data/local/tmp/mjvirgl.XXXXXX)"
socket="$work/vtest.sock"
server_pid=""
cleanup() {
    if [ -n "$server_pid" ]; then kill "$server_pid" 2>/dev/null || true; wait "$server_pid" 2>/dev/null || true; fi
    rm -rf "$work"
}
trap cleanup EXIT HUP INT TERM
chmod u+x "$host/bin/virgl_test_server" "$client/bin/virpipe_smoke"
echo "Starting VirGL host in private directory"
# Keep Mesa libraries out of the host's linker namespace.
env LD_LIBRARY_PATH="$host/lib" "$host/bin/virgl_test_server" \
    --use-egl-surfaceless --use-gles --socket-path "$socket" \
    >"$client/virgl-host.log" 2>&1 &
server_pid=$!
i=0
while [ ! -S "$socket" ]; do
    if ! kill -0 "$server_pid" 2>/dev/null || [ "$i" -ge 100 ]; then
        echo "VTest server did not start"; cat "$client/virgl-host.log"; exit 1
    fi
    i=$((i+1)); sleep 0.1
done
echo "Testing Mesa client via $socket"
unset MESA_GL_VERSION_OVERRIDE MESA_GLSL_VERSION_OVERRIDE MESA_LOADER_DRIVER_OVERRIDE
set +e
env LD_LIBRARY_PATH="$client/lib" EGL_PLATFORM=surfaceless \
    GALLIUM_DRIVER=virpipe LIBGL_ALWAYS_SOFTWARE=true VTEST_SOCKET_NAME="$socket" \
    timeout 45 "$client/bin/virpipe_smoke" "$client/lib/libEGL_mesa.so" \
    >"$client/virgl-client.log" 2>&1
status=$?
set -e
cat "$client/virgl-client.log"
echo "Host log: $client/virgl-host.log"
exit "$status"
