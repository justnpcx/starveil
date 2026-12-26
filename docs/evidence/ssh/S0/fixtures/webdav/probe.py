#!/usr/bin/env python3
import http.client, json, os, subprocess, sys, time

def req(port, method, path, body=None, headers=None):
    c = http.client.HTTPConnection("127.0.0.1", port, timeout=5)
    c.request(method, path, body=body, headers=headers or {})
    r = c.getresponse()
    data = r.read()
    hdrs = dict(r.getheaders())
    c.close()
    return r.status, hdrs.get("ETag"), data

def wait(port, proc):
    for _ in range(50):
        if proc.poll() is not None:
            return False
        try:
            req(port, "HEAD", "/ping"); return True
        except OSError:
            time.sleep(0.1)
    return False

def run(mode, port):
    extra = ["--no-if-match"] if mode == "no_if_match" else []
    proc = subprocess.Popen([sys.executable, os.path.join(os.path.dirname(__file__), "server.py"), "--port", str(port)] + extra,
                            stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    try:
        if not wait(port, proc):
            print(mode, "FAIL server"); return False
        results = []
        st, etag1, _ = req(port, "PUT", "/starveil-sync/v1/objects/1-a.bin", b"one", {"Content-Type": "application/octet-stream"})
        results.append(("create", st == 201 and etag1 is not None, (st, etag1)))
        st, etag2, _ = req(port, "PUT", "/starveil-sync/v1/objects/2-b.bin", b"two", {"Content-Type": "application/octet-stream"})
        results.append(("create2", st == 201, (st, etag2)))
        st, _, _ = req(port, "PUT", "/starveil-sync/v1/objects/2-b.bin", b"stale", {"If-Match": etag1})
        results.append(("stale_if_match_rejected", (st == 412) if mode == "etag_if_match" else (st == 200), st))
        st, etag3, _ = req(port, "PUT", "/starveil-sync/v1/objects/2-b.bin", b"new", {"If-Match": etag2})
        results.append(("fresh_if_match_ok", st == 200 and etag3 != etag2, (st, etag3)))
        st, etag4, data = req(port, "GET", "/starveil-sync/v1/objects/2-b.bin")
        results.append(("get_returns_new", st == 200 and data == b"new" and etag4 == etag3, (st, etag4, data)))
        ok = all(r[1] for r in results)
        for name, passed, detail in results:
            print(f"  [{mode}] {name}: {'PASS' if passed else 'FAIL'} {detail}")
        return ok
    finally:
        proc.terminate()
        try: proc.wait(timeout=3)
        except subprocess.TimeoutExpired: proc.kill()

if __name__ == "__main__":
    a = run("etag_if_match", 18080)
    b = run("no_if_match", 18081)
    print("SUMMARY", "PASS" if a and b else "FAIL")
    sys.exit(0 if a and b else 1)
