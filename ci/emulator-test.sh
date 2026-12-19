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
adb install -r airplay-firestick.apk 2>&1 | tee $OUT/install.txt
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
  R=$(printf 'GET /info RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: AirPlay/550.10\r\n\r\n' | timeout 5 nc -q 3 127.0.0.1 $P | head -c 400)
  echo "port $P -> $(echo "$R" | head -1)" | tee -a $OUT/ports.txt
  echo "$R" | grep -q "200 OK" && OK=1
done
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
