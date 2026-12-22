"""Test web server: the same video behind links that say nothing about their format."""
import os, sys
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "hls")


class H(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=ROOT, **k)

    def _file(self, name, ctype):
        d = open(os.path.join(ROOT, name), "rb").read()
        self.send_response(200); self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(d))); self.end_headers(); self.wfile.write(d)

    def do_GET(self):
        p = self.path.split("?")[0]
        if p == "/watch": return self._file("index.m3u8", "text/plain")
        if p == "/dash/stream": return self._file("dash/m.mpd", "application/octet-stream")
        if p == "/file": return self._file("clip.mp4", "application/octet-stream")
        if p == "/go":
            self.send_response(302); self.send_header("Location", "/watch?x=1"); self.end_headers(); return
        if p == "/denied":
            self.send_response(403); self.end_headers(); return
        super().do_GET()


ThreadingHTTPServer(("0.0.0.0", int(sys.argv[1])), H).serve_forever()
