#!/usr/bin/env python3
"""S0 gate 4 probe: sing-box socks inbound `users`, route `auth_user`, no-fallback."""
import json, os, socket, struct, subprocess, sys, tempfile, threading, time

BIN = os.environ.get("SING_BOX", "/tmp/sing-box-probe")
PORT = 2082
ECHO_PORT = 19999

def echo_server(stop):
    s = socket.socket(); s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(("127.0.0.1", ECHO_PORT)); s.listen(8); s.settimeout(0.2)
    while not stop.is_set():
        try: c, _ = s.accept()
        except socket.timeout: continue
        def h(c):
            try:
                while True:
                    d = c.recv(1024)
                    if not d: break
                    c.sendall(d)
            finally: c.close()
        threading.Thread(target=h, args=(c,), daemon=True).start()
    s.close()

def socks_connect(port, user=None, password=None, host="127.0.0.1", target_port=ECHO_PORT, atyp="ipv4", timeout=2.0):
    s = socket.create_connection(("127.0.0.1", port), timeout=timeout)
    s.settimeout(timeout)
    try:
        if user is None:
            s.sendall(b"\x05\x01\x00")
        else:
            s.sendall(b"\x05\x01\x02")
        resp = s.recv(2)
        if len(resp) < 2:
            return ("greeting-eof", resp)
        if resp[0] != 5:
            return ("bad-version", resp)
        if resp[1] == 0xFF:
            return ("no-acceptable-method", resp)
        if resp[1] == 0x02:
            u = user.encode(); p = password.encode()
            s.sendall(b"\x01" + bytes([len(u)]) + u + bytes([len(p)]) + p)
            ar = s.recv(2)
            if len(ar) < 2:
                return ("auth-eof", ar)
            if ar[1] != 0:
                return ("auth-failed", ar)
        if atyp == "domain":
            addr = b"\x03" + bytes([len(host)]) + host.encode()
        else:
            addr = b"\x01" + socket.inet_aton(host)
        s.sendall(b"\x05\x01\x00" + addr + struct.pack(">H", target_port))
        rep = s.recv(10)
        if len(rep) < 2:
            return ("connect-eof", rep)
        if rep[1] != 0:
            return ("connect-rejected", rep)
        s.sendall(b"PING")
        data = s.recv(4)
        return ("ok", data)
    except Exception as e:
        return ("exception", type(e).__name__ + ":" + str(e))
    finally:
        s.close()

def wait_port(port, proc, timeout=8):
    end = time.time() + timeout
    while time.time() < end:
        if proc.poll() is not None:
            return False
        try:
            c = socket.create_connection(("127.0.0.1", port), timeout=0.2); c.close(); return True
        except OSError:
            time.sleep(0.1)
    return False

def base_config(final="direct", rules=None):
    return {
        "log": {"level": "info"},
        "inbounds": [{
            "type": "socks", "tag": "ssh-in", "listen": "127.0.0.1", "listen_port": PORT,
            "users": [
                {"username": "ssh-split", "password": "split-secret"},
                {"username": "ssh-node-deadbeef", "password": "node-secret"},
            ],
        }],
        "outbounds": [
            {"type": "direct", "tag": "direct"},
            {"type": "socks", "tag": "dead-node", "server": "127.0.0.1", "server_port": 1, "version": "5"},
        ],
        "route": {
            "rules": rules if rules is not None else [
                {"auth_user": ["ssh-node-deadbeef"], "action": "reject"},
                {"auth_user": ["ssh-split"], "outbound": "direct"},
            ],
            "final": final,
        },
    }

def run_case(name, cfg, fn):
    d = tempfile.mkdtemp(prefix="sbprobe-")
    p = os.path.join(d, "config.json")
    with open(p, "w") as f: json.dump(cfg, f)
    proc = subprocess.Popen([BIN, "run", "-c", p], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    try:
        if not wait_port(PORT, proc):
            out = proc.stdout.read() if proc.poll() is not None else "(still running)"
            print(f"CASE {name}: FAIL server not listening: {out[:800]}")
            return False
        ok = fn()
        print(f"CASE {name}: {'PASS' if ok else 'FAIL'}")
        return ok
    finally:
        proc.terminate()
        try: proc.wait(timeout=3)
        except subprocess.TimeoutExpired: proc.kill()

def main():
    stop = threading.Event()
    threading.Thread(target=echo_server, args=(stop,), daemon=True).start()
    time.sleep(0.2)
    results = []

    # 1. users: no-auth must be rejected
    def c1():
        r = socks_connect(PORT, user=None)
        print("  no-auth ->", r)
        return r[0] in ("no-acceptable-method", "greeting-eof")
    results.append(run_case("users_no_auth_rejected", base_config(), c1))

    # 2. users: wrong password rejected
    def c2():
        r = socks_connect(PORT, user="ssh-split", password="wrong")
        print("  wrong-pass ->", r)
        return r[0] in ("auth-failed", "auth-eof")
    results.append(run_case("users_wrong_password_rejected", base_config(), c2))

    # 3. auth_user ssh-split routes to direct and relays
    def c3():
        r = socks_connect(PORT, user="ssh-split", password="split-secret")
        print("  ssh-split ->", r)
        return r == ("ok", b"PING")
    results.append(run_case("auth_user_split_to_direct", base_config(), c3))

    # 4. auth_user ssh-node-* rejected even though final is direct
    def c4():
        r = socks_connect(PORT, user="ssh-node-deadbeef", password="node-secret")
        print("  ssh-node-* ->", r)
        return r[0] in ("connect-rejected", "connect-eof", "exception")
    results.append(run_case("auth_user_node_rejected", base_config(), c4))

    # 5. final=dead-node: ssh-split must fail, NOT silently fall back to direct outbound
    def c5():
        r = socks_connect(PORT, user="ssh-split", password="split-secret")
        print("  final=dead-node ssh-split ->", r)
        return r != ("ok", b"PING")
    results.append(run_case("no_silent_direct_fallback", base_config(final="dead-node", rules=[
        {"auth_user": ["ssh-node-deadbeef"], "action": "reject"},
    ]), c5))

    # 6. domain ATYP accepted by socks inbound (ssh-split, direct resolves localhost)
    def c6():
        r = socks_connect(PORT, user="ssh-split", password="split-secret", host="localhost", atyp="domain")
        print("  domain localhost ->", r)
        return r == ("ok", b"PING")
    results.append(run_case("socks_domain_atyp", base_config(), c6))

    stop.set()
    print(f"SUMMARY {sum(results)}/{len(results)} passed")
    sys.exit(0 if all(results) else 1)

if __name__ == "__main__":
    main()
