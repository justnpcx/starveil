#!/usr/bin/env python3
"""Independent unpack of a Starveil SVS1 sync envelope (F-2 evidence helper).

Implements the header layout and slot/payload AEAD AD rules from the F segment
spec with Python `cryptography` (Argon2id + ChaCha20-Poly1305) to cross-check
the Kotlin/BouncyCastle implementation. Prints only structural summaries so
no payload secrets or host identifiers are written to logs.
"""
import argparse
import hashlib
import json
import struct
import sys

from cryptography.hazmat.primitives.ciphers.aead import ChaCha20Poly1305
from cryptography.hazmat.primitives.kdf.argon2 import Argon2id

MAGIC = b"SVS1"
HEADER_LEN = 223
PASS_WRAP_INFO = b"SVS1-pass-wrap"
RECOVERY_WRAP_INFO = b"SVS1-recovery-wrap"


def parse_header(data: bytes) -> dict:
    if len(data) < HEADER_LEN:
        raise ValueError("short header")
    if data[:4] != MAGIC:
        raise ValueError("bad magic")
    (format_ver,) = struct.unpack_from(">H", data, 4)
    (header_len,) = struct.unpack_from(">I", data, 6)
    if format_ver != 1 or header_len != HEADER_LEN:
        raise ValueError("unsupported format/header_len")
    kdf_id = data[10]
    (m_kib,) = struct.unpack_from(">I", data, 11)
    t = data[15]
    p = data[16]
    kdf_salt = data[17:33]
    wrap_alg = data[33]
    pass_nonce = data[34:46]
    pass_wrapped = data[46:94]
    recovery_salt = data[94:110]
    recovery_nonce = data[110:122]
    recovery_wrapped = data[122:170]
    (rev,) = struct.unpack_from(">Q", data, 170)
    device_id = data[178:194]
    (created_at,) = struct.unpack_from(">Q", data, 194)
    payload_alg = data[202]
    payload_nonce = data[203:215]
    (payload_len,) = struct.unpack_from(">Q", data, 215)
    if kdf_id != 1 or wrap_alg != 1 or payload_alg != 1:
        raise ValueError("unsupported alg id")
    if len(data) != HEADER_LEN + payload_len:
        raise ValueError("length mismatch")
    return {
        "format_ver": format_ver,
        "header_len": header_len,
        "kdf_id": kdf_id,
        "argon_m_kib": m_kib,
        "argon_t": t,
        "argon_p": p,
        "kdf_salt": kdf_salt,
        "wrap_alg": wrap_alg,
        "pass_nonce": pass_nonce,
        "pass_wrapped": pass_wrapped,
        "recovery_salt": recovery_salt,
        "recovery_nonce": recovery_nonce,
        "recovery_wrapped": recovery_wrapped,
        "rev": rev,
        "device_id": device_id,
        "created_at": created_at,
        "payload_alg": payload_alg,
        "payload_nonce": payload_nonce,
        "payload_len": payload_len,
        "header_bytes": data[:HEADER_LEN],
        "payload_ciphertext": data[HEADER_LEN:],
    }


def pass_wrap_ad(h: dict) -> bytes:
    return (
        PASS_WRAP_INFO
        + struct.pack(">H", h["format_ver"])
        + bytes([h["kdf_id"]])
        + struct.pack(">I", h["argon_m_kib"])
        + bytes([h["argon_t"], h["argon_p"]])
        + h["kdf_salt"]
        + bytes([h["wrap_alg"]])
    )


def unpack(data: bytes, passphrase: str) -> tuple[dict, dict]:
    h = parse_header(data)
    kek = Argon2id(
        salt=h["kdf_salt"],
        length=32,
        iterations=h["argon_t"],
        lanes=h["argon_p"],
        memory_cost=h["argon_m_kib"],
    ).derive(passphrase.encode("utf-8"))
    vmk = ChaCha20Poly1305(kek).decrypt(
        h["pass_nonce"], h["pass_wrapped"], pass_wrap_ad(h)
    )
    plain = ChaCha20Poly1305(vmk).decrypt(
        h["payload_nonce"], h["payload_ciphertext"], h["header_bytes"]
    )
    return h, json.loads(plain.decode("utf-8"))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--file", required=True)
    ap.add_argument("--passphrase", required=True)
    ap.add_argument("--summary-only", action="store_true")
    args = ap.parse_args()
    with open(args.file, "rb") as f:
        data = f.read()
    try:
        h, payload = unpack(data, args.passphrase)
    except Exception as exc:  # noqa: BLE001
        print(json.dumps({"ok": False, "error": type(exc).__name__}, ensure_ascii=False))
        return 2
    records = payload.get("records", [])
    tombstones = payload.get("tombstones", [])
    counts: dict[str, int] = {}
    for r in records:
        counts[r.get("entity_type", "?")] = counts.get(r.get("entity_type", "?"), 0) + 1
    hosts = [r for r in records if r.get("entity_type") == "host"]
    keys = [r for r in records if r.get("entity_type") == "key"]
    subs = [r for r in records if r.get("entity_type") == "subscription"]
    checks = {
        "host_password_fields": sum(1 for r in hosts if "password" in r),
        "key_private_key_fields": sum(1 for r in keys if "private_key" in r),
        "subscription_records": len(subs),
    }
    summary = {
        "ok": True,
        "bytes": len(data),
        "format_ver": h["format_ver"],
        "kdf_id": h["kdf_id"],
        "argon_m_kib": h["argon_m_kib"],
        "argon_t": h["argon_t"],
        "argon_p": h["argon_p"],
        "rev": h["rev"],
        "payload_len": h["payload_len"],
        "header_sha256": hashlib.sha256(h["header_bytes"]).hexdigest(),
        "schema_ver": payload.get("schema_ver"),
        "record_counts": dict(sorted(counts.items())),
        "tombstone_count": len(tombstones),
        "checks": checks,
        "t2_default_off_clean": (
            checks["host_password_fields"] == 0
            and checks["key_private_key_fields"] == 0
            and checks["subscription_records"] == 0
        ),
    }
    if not args.summary_only:
        summary["pref_keys"] = sorted(
            r.get("key", "") for r in records if r.get("entity_type") == "pref"
        )
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
