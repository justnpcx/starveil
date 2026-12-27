import os, select, sys, termios, time

fd = sys.stdin.fileno()
old = termios.tcgetattr(fd)
# raw, no echo, nonblocking reads via select
tty = termios.tcgetattr(fd)
tty[0] &= ~(termios.ICANON | termios.ECHO | termios.ISIG)
tty[3] &= ~(termios.ICANON | termios.ECHO | termios.ISIG)
tty[6][termios.VMIN] = 0
tty[6][termios.VTIME] = 0
termios.tcsetattr(fd, termios.TCSANOW, tty)

def drain():
    out = b''
    while True:
        r, _, _ = select.select([fd], [], [], 0)
        if not r:
            break
        chunk = os.read(fd, 4096)
        if not chunk:
            break
        out += chunk
    return out

cases = [
    ('DA1', b'\x1b[c'),
    ('DA2', b'\x1b[>c'),
    ('DSR5', b'\x1b[5n'),
    ('CPR6', b'\x1b[6n'),
    ('DECRQM2004', b'\x1b[?2004$p'),
    ('DECRQSSm', b'\x1bP$qm\x1b\\'),
    ('XTVERSION', b'\x1b[>q'),
    ('XTWINOPS18t', b'\x1b[18t'),
    ('XTWINOPS21t', b'\x1b[21t'),
    ('FOCUS_IN', b'\x1b[I'),
    ('FOCUS_OUT', b'\x1b[O'),
    ('OSC52_READ', b'\x1b]52;c;?\x07'),
    ('OSC10_QUERY', b'\x1b]10;?\x07'),
    ('OSC11_QUERY', b'\x1b]11;?\x07'),
    ('OSC4_QUERY', b'\x1b]4;1;?\x07'),
    ('OSC0_TITLE', b'\x1b]0;C5-TITLE\x07'),
    ('OSC2_TITLE', b'\x1b]2;C5-TITLE2\x07'),
    ('DECID', b'\x1bZ'),
]
drain()
results = []
for name, seq in cases:
    os.write(1, seq)
    time.sleep(0.35)
    got = drain()
    results.append((name, got))
    sys.stdout.write('\r\n')
    sys.stdout.flush()

sys.stdout.write('\r\n=== QUERY RESULTS (expect all 0 bytes) ===\r\n')
for name, got in results:
    sys.stdout.write(f'{name:14s} recv={len(got)} hex={got.hex()}\r\n')
sys.stdout.write('KEY_WAIT: tap a key now\r\n')
sys.stdout.flush()
# wait up to 9s for keyboard byte from the app
deadline = time.time() + 9
key = b''
while time.time() < deadline:
    r, _, _ = select.select([fd], [], [], 0.2)
    if r:
        key += os.read(fd, 4096)
        if key:
            break
sys.stdout.write(f'KEY_RECV={len(key)} hex={key.hex()}\r\n')
sys.stdout.write('QUERY_PROBE_DONE\r\n')
sys.stdout.flush()
termios.tcsetattr(fd, termios.TCSANOW, old)
with open('/tmp/query_result.txt', 'w') as f:
    for name, got in results:
        f.write(f'{name} recv={len(got)} hex={got.hex()}\n')
    f.write(f'KEY recv={len(key)} hex={key.hex()}\n')
