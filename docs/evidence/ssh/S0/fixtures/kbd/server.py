#!/usr/bin/env python3
"""S0 fixture: multi-round, multi-prompt keyboard-interactive server (Paramiko)."""
import os, socket, threading, sys
import paramiko
from paramiko import ServerInterface, SFTPServerInterface, AUTH_SUCCESSFUL, AUTH_FAILED, InteractiveQuery

HOST_KEY = os.environ.get("KBD_HOST_KEY", "/tmp/starveil-kbd/host_ed25519")
PORT = int(os.environ.get("KBD_PORT", "2223"))
USER = "svtest"

class Server(ServerInterface):
    def __init__(self):
        self.round = 0
        self.username = None

    def get_allowed_auths(self, username):
        return "keyboard-interactive,password"

    def check_auth_none(self, username):
        return AUTH_FAILED

    def check_auth_password(self, username, password):
        return AUTH_SUCCESSFUL if (username == USER and password == "SvTestPass123!") else AUTH_FAILED

    def check_auth_interactive(self, username, submethods):
        self.username = username
        self.round = 1
        if username != USER:
            return AUTH_FAILED
        q = InteractiveQuery("Two-round check", "S0 multi-prompt fixture", ("User code: ", True), ("PIN: ", False))
        return q

    def check_auth_interactive_response(self, responses):
        if self.round == 1:
            ok = list(responses) == ["alpha", "1234"]
            self.round = 2
            if not ok:
                return AUTH_FAILED
            return InteractiveQuery("Second round", "", ("OTP: ", False))
        if self.round == 2:
            return AUTH_SUCCESSFUL if list(responses) == ["567890"] else AUTH_FAILED
        return AUTH_FAILED

    def check_channel_request(self, kind, chanid):
        if kind == "session":
            return paramiko.OPEN_SUCCEEDED
        return paramiko.OPEN_FAILED_ADMINISTRATIVELY_PROHIBITED

    def check_channel_pty_request(self, channel, term, width, height, pixelwidth, pixelheight, modes):
        return True

    def check_channel_shell_request(self, channel):
        return True

class SubsystemHandler(paramiko.SubsystemHandler):
    def start_subsystem(self, name, transport, channel):
        channel.sendall(b"sftp-fixture\n")
        channel.close()

def handle(client, addr):
    t = paramiko.Transport(client)
    t.add_server_key(paramiko.Ed25519Key.from_private_key_file(HOST_KEY))
    t.set_subsystem_handler("sftp", SubsystemHandler)
    server = Server()
    t.start_server(server=server)
    while t.is_active():
        chan = t.accept(1)
        if chan is None:
            continue
        try:
            chan.sendall(b"KBD_FIXTURE_OK\r\n")
            while True:
                data = chan.recv(4096)
                if not data:
                    break
                chan.sendall(data)
        except Exception:
            pass
        finally:
            chan.close()

def main():
    if not os.path.exists(HOST_KEY):
        raise SystemExit(f"missing host key {HOST_KEY}; run ssh-keygen -t ed25519 -N '' -f {HOST_KEY}")
    s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(("127.0.0.1", PORT))
    s.listen(16)
    print(f"listening on 127.0.0.1:{PORT}", flush=True)
    while True:
        client, addr = s.accept()
        threading.Thread(target=handle, args=(client, addr), daemon=True).start()

if __name__ == "__main__":
    main()
