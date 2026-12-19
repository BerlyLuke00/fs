#!/usr/bin/env bash
# Smoke test on an Android 5.1 (API 22) emulator, the same Android level as Fire OS 5.
# Checks: APK installs, app starts without crashing, the AirPlay server opens a TCP port
# and answers an AirPlay "GET /info" request, and nothing crashes over ~60 s.
set -u
OUT=test-out; mkdir -p $OUT
PKG=io.github.jqssun.airplay.firestick
fail() { echo "FAIL: $*"; echo "FAIL: $*" > $OUT/result.txt; adb logcat -d > $OUT/logcat.txt; exit 1; }

adb shell getprop ro.build.version.sdk | tee $OUT/sdk.txt
adb logcat -c
adb install -r a.apk 2>&1 | tee $OUT/install.txt
grep -q Success $OUT/install.txt || fail "install"

adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null
sleep 25
adb exec-out screencap -p > $OUT/screen-1.png

PID=$(adb shell pidof $PKG 2>/dev/null | tr -d '\r')
[ -z "$PID" ] && PID=$(adb shell ps | grep "$PKG" | awk '{print $2}' | head -1 | tr -d '\r')
[ -z "$PID" ] && fail "app process not running after launch"
echo "pid $PID"

adb logcat -d > $OUT/logcat-start.txt
if grep -E "FATAL EXCEPTION|AndroidRuntime: FATAL|SIGSEGV|SIGABRT|UnsatisfiedLinkError|NoSuchMethodError|NoClassDefFoundError" $OUT/logcat-start.txt | grep -v "^--"; then
  fail "crash in logcat after start"
fi

# app uid -> listening TCP ports
UID_APP=$(adb shell dumpsys package $PKG | grep -m1 "userId=" | sed 's/.*userId=\([0-9]*\).*/\1/' | tr -d '\r')
echo "uid $UID_APP"
PORTS=$(adb shell cat /proc/net/tcp /proc/net/tcp6 | awk -v u="$UID_APP" '$4=="0A" && $8==u {split($2,a,":"); print a[2]}' | sort -u | tr -d '\r')
echo "listening hex ports: $PORTS" | tee $OUT/ports.txt
[ -z "$PORTS" ] && fail "AirPlay server is not listening on any TCP port"

OK=0
for H in $PORTS; do
  P=$((16#$H))
  adb forward tcp:$P tcp:$P
  R=$(python3 - "$P" <<'PY'
import socket, sys, time
p = int(sys.argv[1]); out = b""
try:
    s = socket.create_connection(("127.0.0.1", p), timeout=8)
    s.sendall(b"GET /info RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: AirPlay/550.10\r\nX-Apple-ProtocolVersion: 1\r\nContent-Length: 0\r\n\r\n")
    end = time.time() + 8
    while time.time() < end:
        try:
            b = s.recv(4096)
        except socket.timeout:
            break
        if not b: break
        out += b
        if b"\r\n\r\n" in out and len(out) > 60: break
except Exception as e:
    print("socket error:", e)
print(out[:300])
PY
)
  echo "port $P -> $(echo "$R" | head -1)" | tee -a $OUT/ports.txt
  echo "$R" | grep -q "200 OK" && OK=1
done
adb shell cat /proc/net/tcp /proc/net/tcp6 | grep -i " 0A " | head
echo "---- app log ----"
adb logcat -d | grep -iE "airplay|raop|httpd|uxplay|dnssd|nsd" | tail -120
[ $OK = 1 ] || fail "no port answered AirPlay GET /info with 200 OK"

# leave it running a bit longer, then press DPAD keys like the Fire TV remote
for k in 20 20 21 22 23; do adb shell input keyevent $k; sleep 2; done
sleep 30
adb exec-out screencap -p > $OUT/screen-2.png
adb logcat -d > $OUT/logcat.txt
if grep -E "FATAL EXCEPTION|SIGSEGV|SIGABRT|NoSuchMethodError|NoClassDefFoundError" $OUT/logcat.txt; then
  fail "crash later in logcat"
fi
PID2=$(adb shell ps | grep "$PKG" | awk '{print $2}' | head -1 | tr -d '\r')
[ -z "$PID2" ] && fail "app died during the test"
echo "PASS" | tee $OUT/result.txt
