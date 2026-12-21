"""Minimal AirPlay "video" sender: POST /play with a plain HLS URL, then poll /playback-info."""
import re, socket, sys, time

port, url, secs = int(sys.argv[1]), sys.argv[2], int(sys.argv[3])
SID = "11111111-2222-3333-4444-555555555555"


def req(s, method, path, body=b"", ctype=None):
    h = [f"{method} {path} HTTP/1.1", f"X-Apple-Session-ID: {SID}", "User-Agent: AirPlay/550.10",
         f"Content-Length: {len(body)}"]
    if ctype:
        h.append(f"Content-Type: {ctype}")
    s.sendall("\r\n".join(h).encode() + b"\r\n\r\n" + body)
    buf = b""
    while b"\r\n\r\n" not in buf:
        d = s.recv(4096)
        if not d:
            raise ConnectionError(f"closed during {path}: {buf[:80]!r}")
        buf += d
    head, rest = buf.split(b"\r\n\r\n", 1)
    m = re.search(rb"content-length: *(\d+)", head, re.I)
    n = int(m.group(1)) if m else 0
    while len(rest) < n:
        d = s.recv(4096)
        if not d:
            break
        rest += d
    return head.split(b"\r\n")[0].decode(), rest.decode("utf8", "replace")


def conn():
    s = socket.create_connection(("127.0.0.1", port), timeout=25)
    return s


ctl, poll = conn(), conn()
print("server-info", req(ctl, "GET", "/server-info")[0], flush=True)
body = f"Content-Location: {url}\r\nStart-Position: 0\r\n".encode()
print("play", req(ctl, "POST", "/play", body, "text/parameters")[0], flush=True)
best = 0.0
end = time.time() + secs
while time.time() < end:
    st, txt = req(poll, "GET", "/playback-info")
    p = re.search(r"<key>position</key>\s*<real>([-\d.]+)", txt)
    d = re.search(r"<key>duration</key>\s*<real>([-\d.]+)", txt)
    pos = float(p.group(1)) if p else -1
    print(st, "position", pos, "duration", d.group(1) if d else "?", flush=True)
    best = max(best, pos)
    time.sleep(1.5)
print("BEST", best)
sys.exit(0 if best > 4 else 3)
