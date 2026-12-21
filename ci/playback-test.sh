#!/usr/bin/env bash
# Plays a real HLS video through AirPlay on the Android 5.1 emulator, then restarts the server.
# That ends native threads that have called into Java, the same thing that happens on the
# TV when the iPhone switches from screen mirroring to video.
set -u
OUT=test-out; mkdir -p $OUT
PKG=io.github.jqssun.airplay.firestick
BAD="FATAL EXCEPTION|Fatal signal|without calling DetachCurrentThread|NoSuchMethodError|NoClassDefFoundError"
FAILED=0

pid() { adb shell ps | grep "$PKG" | awk '{print $2}' | head -1 | tr -d '\r'; }
verdict() { # name, log file, pid before
  grep -E "\( *$3\)" "$2" > "$2.app"; set -- "$1" "$2.app" "$3"
  if grep -qE "$BAD" "$2" || [ "$(pid)" != "$3" ]; then
    echo "RESULT $1: CRASH"; FAILED=1
    N=$(grep -nE "$BAD" "$2" | head -1 | cut -d: -f1)
    [ -n "$N" ] && sed -n "$((N>25?N-25:1)),$((N+45))p" "$2"
  else echo "RESULT $1: no crash"; fi
}
port() {
  U=$(adb shell dumpsys package $PKG | grep -m1 "userId=" | sed 's/.*userId=\([0-9]*\).*/\1/' | tr -d '\r')
  H=$(adb shell cat /proc/net/tcp /proc/net/tcp6 | awk -v u="$U" '$4=="0A" && $8==u {split($2,a,":"); print a[2]}' | tr -d '\r' | sort -u | head -1)
  [ -n "$H" ] && echo $((16#$H))
}
launch() {
  adb shell am force-stop $PKG; sleep 2; adb logcat -b main -b system -b crash -c
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null; sleep 20
  P=$(port); echo "port $P pid $(pid)"; adb forward tcp:$P tcp:$P
}

adb install -r a.apk | tail -1
(cd ci/hls && exec python3 -m http.server 8000 > ../../$OUT/http.txt 2>&1) &
WEB=$!

echo "==== 1. video"
launch; P0=$(pid)
(sleep 14; adb exec-out screencap -p > $OUT/play.png) &
SHOT=$!
timeout 90 python3 ci/airplay_play.py "$P" http://10.0.2.2:8000/index.m3u8 20 || { echo "RESULT video-position: FAIL"; FAILED=1; }
wait $SHOT
adb logcat -d > $OUT/logcat-video.txt
verdict video $OUT/logcat-video.txt "$P0"
grep -E "AirPlayVideoPlayer|ExoPlayer|AirPlayService" $OUT/logcat-video.txt | tail -30
cat $OUT/http.txt | tail -12

echo "==== 2. stop (native threads end)"
launch; P0=$(pid)
python3 - "$P" <<'PY'
import socket, sys
s = socket.create_connection(("127.0.0.1", int(sys.argv[1])), timeout=8)
s.sendall(b"GET /info RTSP/1.0\r\nCSeq: 1\r\nContent-Length: 0\r\n\r\n")
print(s.recv(60))
PY
sleep 2
# changing the server name restarts the server: the http thread (attached to Java) exits
adb shell am broadcast -n $PKG/io.github.jqssun.airplay.SettingsReceiver -a io.github.jqssun.airplay.SET_SETTING --es key server_name --es value Test
sleep 8
adb logcat -d > $OUT/logcat-stop.txt
grep -E "Server (stopped|started)|DetachCurrentThread" $OUT/logcat-stop.txt || { echo "RESULT stop: server did not stop"; FAILED=1; }
verdict stop $OUT/logcat-stop.txt "$P0"

kill $WEB
exit $FAILED
