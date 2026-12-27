import sys, time
print("WRAP-BEGIN", flush=True)
for chunk in ("W" * 44, "W" * 44, "W" * 32):
    sys.stdout.write(chunk)
    sys.stdout.flush()
    time.sleep(0.4)
sys.stdout.write("\n")
sys.stdout.flush()
print("WRAP-END", flush=True)
