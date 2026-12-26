#!/usr/bin/env python3
"""Minimal WebDAV-ish object store fixture for S0 gate 5 (ETag/If-Match).

Modes:
  --etag-if-match   strong ETag + If-Match enforcement (412 on mismatch) [Nextcloud/SabreDAV-like]
  --no-if-match     ignores If-Match (always overwrites) — models servers without conditional PUT
"""
import argparse, hashlib, os, sys, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

STORE = {}
LOCK = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    enforce = True

    def log_message(self, fmt, *args):
        sys.stderr.write("REQ " + (fmt % args) + "\n")

    def _etag(self, data: bytes) -> str:
        return '"' + hashlib.sha256(data).hexdigest()[:32] + '"'

    def _send(self, code, body=b"", headers=None):
        self.send_response(code)
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if body:
            self.wfile.write(body)

    def do_PUT(self):
        n = int(self.headers.get("Content-Length", "0"))
        data = self.rfile.read(n) if n else b""
        path = self.path
        with LOCK:
            old = STORE.get(path)
            if self.enforce and "If-Match" in self.headers:
                want = self.headers["If-Match"].strip()
                cur = self._etag(old) if old is not None else None
                if want == "*":
                    ok = old is not None
                else:
                    ok = cur is not None and want == cur
                if not ok:
                    self._send(412, b"Precondition Failed")
                    return
            STORE[path] = data
            etag = self._etag(data)
        self._send(201 if old is None else 200, b"", {"ETag": etag})

    def do_GET(self):
        with LOCK:
            data = STORE.get(self.path)
        if data is None:
            self._send(404, b"Not Found")
        else:
            self._send(200, data, {"ETag": self._etag(data)})

    def do_HEAD(self):
        with LOCK:
            data = STORE.get(self.path)
        if data is None:
            self._send(404)
        else:
            self._send(200, b"", {"ETag": self._etag(data)})

    def do_DELETE(self):
        path = self.path
        with LOCK:
            old = STORE.get(path)
            if self.enforce and "If-Match" in self.headers and old is not None:
                if self.headers["If-Match"].strip() != self._etag(old):
                    self._send(412, b"Precondition Failed")
                    return
            STORE.pop(path, None)
        self._send(204)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=18080)
    ap.add_argument("--no-if-match", action="store_true")
    args = ap.parse_args()
    Handler.enforce = not args.no_if_match
    srv = ThreadingHTTPServer(("127.0.0.1", args.port), Handler)
    print(f"listening {args.port} enforce={Handler.enforce}", flush=True)
    srv.serve_forever()

if __name__ == "__main__":
    main()
