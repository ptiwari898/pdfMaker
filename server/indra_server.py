"""Tiny OCR server for the app: POST a PDF to /ocr, get plain text back.
Setup: pip install indra-ocr   Run: python server/indra_server.py   (listens on 0.0.0.0:8765)
shortcut: no auth and no TLS, trusted home/office LAN only; add a token before exposing it."""
import os, shutil, subprocess, tempfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MAX_BYTES = 100 * 1024 * 1024


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        n = int(self.headers.get("Content-Length", 0))
        if self.path != "/ocr" or not 0 < n <= MAX_BYTES:
            return self._send(400, "bad request")
        with tempfile.TemporaryDirectory() as d:
            pdf = os.path.join(d, "in.pdf")
            with open(pdf, "wb") as f:
                f.write(self.rfile.read(n))
            exe = shutil.which("indra-ocr")
            if not exe:
                return self._send(500, "indra-ocr not installed: pip install indra-ocr")
            r = subprocess.run([exe, pdf, "--mode", "ocr", "--format", "text"],
                               capture_output=True, text=True, encoding="utf-8")
        if r.returncode:
            return self._send(500, r.stderr[-500:])
        self._send(200, r.stdout)

    def _send(self, code, text):
        body = text.encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", 8765), Handler).serve_forever()
