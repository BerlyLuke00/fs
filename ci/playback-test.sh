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
python3 ci/server.py 8000 > $OUT/http.txt 2>&1 &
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

play() { # name, url, expected log line (empty: must play)
  launch; P0=$(pid)
  timeout 60 python3 ci/airplay_play.py "$P" "$2" 10 > $OUT/p.txt 2>&1; RC=$?
  adb logcat -d | grep -E "\( *$P0\)" > $OUT/logcat-$1.txt
  if [ -z "$3" ]; then
    if [ $RC = 0 ]; then echo "RESULT $1: plays, $(tail -1 $OUT/p.txt)"; else echo "RESULT $1: FAIL"; FAILED=1; tail -4 $OUT/p.txt; fi
  elif grep -q "$3" $OUT/logcat-$1.txt; then echo "RESULT $1: expected message"
  else echo "RESULT $1: FAIL, message missing"; FAILED=1; fi
  grep -E "AirPlayService" $OUT/logcat-$1.txt | grep -vE "Sender|Server|volume" | cut -c1-240
  grep -qE "$BAD" $OUT/logcat-$1.txt && { echo "RESULT $1: CRASH"; FAILED=1; grep -E "AndroidRuntime" $OUT/logcat-$1.txt | head -20; }
}
shot() { # small copy of the screen, printed so it can be looked at from the job log
  adb exec-out screencap -p > $OUT/$1.png
  python3 -c "
import sys,io,base64
from PIL import Image
i=Image.open('$OUT/$1.png').convert('RGB'); i.thumbnail((640,640)); b=io.BytesIO(); i.save(b,'JPEG',quality=60)
print('SHOT $1 '+base64.b64encode(b.getvalue()).decode())"
}
pip install -q --break-system-packages pillow 2>&1 | tail -1
echo "==== 3. formats"
play hls-hidden "http://10.0.2.2:8000/watch?id=1" ""
play redirect "http://10.0.2.2:8000/go" ""
play dash-hidden "http://10.0.2.2:8000/dash/stream" ""
play mp4-hidden "http://10.0.2.2:8000/file" ""
play denied "http://10.0.2.2:8000/denied" "HTTP 403"
curl -sI -o /dev/null -w "runner: letsencrypt.org %{http_code}\n" https://letsencrypt.org/
play modern-https "https://letsencrypt.org/" "HTTP 200 da letsencrypt.org"

echo "==== 4. logs screen with the remote"
adb shell wm size 1280x720; adb shell wm density 213; launch
key() { for k in "$@"; do adb shell input keyevent $k; sleep 1; done; }
key 20 20 20 21 21 22 23; sleep 2
shot logs-open
key 19 19 19 19
shot logs-up
key 21 21
shot logs-pages
key 20
shot logs-down

echo "==== 5. power on"
adb root > /dev/null; sleep 4; adb wait-for-device
adb shell input keyevent 3; sleep 1; adb shell am kill $PKG; sleep 1
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -n $PKG/io.github.jqssun.airplay.BootReceiver | tail -1
sleep 20
F=$(adb shell dumpsys activity activities | grep -m1 "mFocusedActivity\|mResumedActivity"); echo "$F"
if echo "$F" | grep -q $PKG; then echo "RESULT power-on: app on screen"; else echo "RESULT power-on: FAIL"; FAILED=1; fi

kill $WEB
exit $FAILED
