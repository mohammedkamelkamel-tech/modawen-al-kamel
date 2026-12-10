#!/usr/bin/env python3
"""
أداة خارجية لتوليد مفاتيح وتراخيص Ed25519 غير المتصلة بالإنترنت لتطبيق «مدونة الكامل».
(تُشغَّل على جهاز المطور فقط — لا ترفع المفتاح الخاص أبداً إلى التطبيق أو GitHub).

المتطلبات:
  - Python 3.8+
  - إما OpenSSL (مثبّت افتراضياً على macOS/Linux/Git Bash) أو مكتبة `cryptography` (`pip install cryptography`).

أمثلة الاستخدام:
  1) توليد زوج مفاتيح جديد (المفتاح الخاص يبقى لديك، والمفتاح العام يوضع في LICENSE_PUBLIC_KEY_B64):
     python3 tools/license_generator.py generate-keys --out-private ed25519_private.pem

  2) توليد ترخيص دائم مرتبط بمعرّف جهاز محدد:
     python3 tools/license_generator.py sign \
       --private-key ed25519_private.pem \
       --device-id MK-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX \
       --holder "اسم العميل" \
       --plan "دائم" \
       --out customer.lic

  3) توليد ترخيص محدد المدة (تاريخ انتهاء YYYY-MM-DD):
     python3 tools/license_generator.py sign \
       --private-key ed25519_private.pem \
       --device-id MK-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX \
       --holder "اسم العميل" \
       --plan "سنوي" \
       --expires 2027-12-31 \
       --out customer_annual.lic

  4) التحقق محلياً من ترخيص مولّد:
     python3 tools/license_generator.py verify \
       --public-key "<BASE64_PUBLIC_KEY>" \
       --license "MKLIC1...."
"""

import argparse
import base64
import datetime
import json
import os
import shutil
import subprocess
import sys
import tempfile

APP_ID = "com.aistudio.modawenalkamel.mk74pz"
TOKEN_PREFIX = "MKLIC1"
ED25519_SPKI_PREFIX = bytes.fromhex("302a300506032b6570032100")


def b64url_encode(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def b64url_decode(text: str) -> bytes:
    cleaned = text.strip().replace("-", "+").replace("_", "/")
    pad = (-len(cleaned)) % 4
    return base64.b64decode(cleaned + ("=" * pad))


def has_cryptography() -> bool:
    try:
        import cryptography.hazmat.primitives.asymmetric.ed25519  # noqa: F401
        return True
    except ImportError:
        return False


def ensure_openssl() -> str:
    exe = shutil.which("openssl")
    if not exe:
        sys.exit("Error: Install either OpenSSL or `pip install cryptography` to use Ed25519.")
    return exe


def cmd_generate_keys(args: argparse.Namespace) -> None:
    priv_path = args.out_private
    if os.path.exists(priv_path) and not args.force:
        sys.exit(f"Refusing to overwrite existing private key '{priv_path}'. Use --force if intentional.")

    if has_cryptography():
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

        priv = Ed25519PrivateKey.generate()
        priv_pem = priv.private_bytes(
            encoding=serialization.Encoding.PEM,
            format=serialization.PrivateFormat.PKCS8,
            encryption_algorithm=serialization.NoEncryption(),
        )
        raw_pub = priv.public_key().public_bytes(
            encoding=serialization.Encoding.Raw,
            format=serialization.PublicFormat.Raw,
        )
        with open(priv_path, "wb") as fh:
            fh.write(priv_pem)
    else:
        openssl = ensure_openssl()
        subprocess.run(
            [openssl, "genpkey", "-algorithm", "ED25519", "-out", priv_path],
            check=True,
        )
        der_pub = subprocess.run(
            [openssl, "pkey", "-in", priv_path, "-pubout", "-outform", "DER"],
            check=True,
            capture_output=True,
        ).stdout
        if len(der_pub) != 44 or not der_pub.startswith(ED25519_SPKI_PREFIX):
            sys.exit("Unexpected Ed25519 SPKI DER public key length from OpenSSL.")
        raw_pub = der_pub[12:]

    try:
        os.chmod(priv_path, 0o600)
    except OSError:
        pass

    pub_b64 = base64.b64encode(raw_pub).decode("ascii")
    print("============================================================")
    print(f"Private key saved (KEEP SECRET OFFLINE): {priv_path}")
    print(f"LICENSE_PUBLIC_KEY_B64 (put in GitHub Secret or OfflineLicenseConfig.kt):")
    print(pub_b64)
    print("============================================================")


def sign_bytes_ed25519(private_key_path: str, message: bytes) -> bytes:
    if has_cryptography():
        from cryptography.hazmat.primitives import serialization

        with open(private_key_path, "rb") as fh:
            priv = serialization.load_pem_private_key(fh.read(), password=None)
        return priv.sign(message)

    openssl = ensure_openssl()
    with tempfile.TemporaryDirectory() as tmpdir:
        msg_path = os.path.join(tmpdir, "msg.bin")
        sig_path = os.path.join(tmpdir, "sig.bin")
        with open(msg_path, "wb") as fh:
            fh.write(message)
        subprocess.run(
            [
                openssl,
                "pkeyutl",
                "-sign",
                "-inkey",
                private_key_path,
                "-rawin",
                "-in",
                msg_path,
                "-out",
                sig_path,
            ],
            check=True,
        )
        with open(sig_path, "rb") as fh:
            return fh.read()


def verify_bytes_ed25519(public_key_b64: str, message: bytes, signature: bytes) -> bool:
    raw = base64.b64decode(public_key_b64.strip())
    if len(raw) == 44 and raw.startswith(ED25519_SPKI_PREFIX):
        raw = raw[12:]
    if len(raw) != 32:
        sys.exit("Public key must be 32 raw bytes (or 44-byte Ed25519 SPKI DER) in Base64.")

    if has_cryptography():
        from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

        pub = Ed25519PublicKey.from_public_bytes(raw)
        try:
            pub.verify(signature, message)
            return True
        except Exception:
            return False

    openssl = ensure_openssl()
    spki_der = ED25519_SPKI_PREFIX + raw
    with tempfile.TemporaryDirectory() as tmpdir:
        pub_path = os.path.join(tmpdir, "pub.der")
        msg_path = os.path.join(tmpdir, "msg.bin")
        sig_path = os.path.join(tmpdir, "sig.bin")
        with open(pub_path, "wb") as fh:
            fh.write(spki_der)
        with open(msg_path, "wb") as fh:
            fh.write(message)
        with open(sig_path, "wb") as fh:
            fh.write(signature)
        res = subprocess.run(
            [
                openssl,
                "pkeyutl",
                "-verify",
                "-pubin",
                "-keyform",
                "DER",
                "-inkey",
                pub_path,
                "-rawin",
                "-in",
                msg_path,
                "-sigfile",
                sig_path,
            ],
            capture_output=True,
        )
        return res.returncode == 0


def cmd_sign(args: argparse.Namespace) -> None:
    if not os.path.exists(args.private_key):
        sys.exit(f"Private key not found: {args.private_key}")

    issued_at = args.issued_at or datetime.date.today().isoformat()
    payload = {
        "appId": args.app_id,
        "deviceId": args.device_id.strip(),
        "holder": args.holder.strip(),
        "plan": args.plan.strip(),
        "issuedAt": issued_at,
        "expiresAt": args.expires.strip() if args.expires else None,
    }
    payload_json = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    payload_b64 = b64url_encode(payload_json)
    signing_input = f"{TOKEN_PREFIX}.{payload_b64}".encode("utf-8")
    signature = sign_bytes_ed25519(args.private_key, signing_input)
    if len(signature) != 64:
        sys.exit(f"Unexpected Ed25519 signature length: {len(signature)} bytes.")

    token = f"{TOKEN_PREFIX}.{payload_b64}.{b64url_encode(signature)}"
    if args.out:
        with open(args.out, "w", encoding="utf-8") as fh:
            fh.write(token + "\n")
        print(f"License saved to: {args.out}")
    print(token)


def cmd_verify(args: argparse.Namespace) -> None:
    token = args.license.strip()
    if os.path.isfile(token):
        with open(token, "r", encoding="utf-8") as fh:
            token = fh.read().strip()

    parts = token.split(".")
    if len(parts) != 3 or parts[0] != TOKEN_PREFIX:
        sys.exit("INVALID: Malformed token format.")

    signing_input = f"{parts[0]}.{parts[1]}".encode("utf-8")
    signature = b64url_decode(parts[2])
    ok = verify_bytes_ed25519(args.public_key, signing_input, signature)
    if not ok:
        sys.exit("INVALID: Ed25519 signature verification failed.")

    payload = json.loads(b64url_decode(parts[1]).decode("utf-8"))
    print("VALID Ed25519 SIGNATURE!")
    print(json.dumps(payload, ensure_ascii=False, indent=2))


def main() -> None:
    parser = argparse.ArgumentParser(description="Modawen Al-Kamel Offline Ed25519 License Tool")
    sub = parser.add_subparsers(dest="command", required=True)

    p_gen = sub.add_parser("generate-keys", help="Generate a new Ed25519 keypair")
    p_gen.add_argument("--out-private", default="ed25519_private.pem", help="Output private key PEM path")
    p_gen.add_argument("--force", action="store_true", help="Overwrite existing private key")
    p_gen.set_defaults(func=cmd_generate_keys)

    p_sign = sub.add_parser("sign", help="Sign a device-bound offline license token")
    p_sign.add_argument("--private-key", required=True, help="Path to Ed25519 private key PEM")
    p_sign.add_argument("--device-id", required=True, help="Fixed Device ID from app screen (MK-...)")
    p_sign.add_argument("--holder", default="", help="Customer or business name")
    p_sign.add_argument("--plan", default="دائم", help="License plan label")
    p_sign.add_argument("--issued-at", default="", help="Issue date YYYY-MM-DD (default: today)")
    p_sign.add_argument("--expires", default="", help="Optional expiry date YYYY-MM-DD (omit for lifetime)")
    p_sign.add_argument("--app-id", default=APP_ID, help="Android applicationId")
    p_sign.add_argument("--out", default="", help="Optional output .lic file path")
    p_sign.set_defaults(func=cmd_sign)

    p_ver = sub.add_parser("verify", help="Verify a license token with a Base64 public key")
    p_ver.add_argument("--public-key", required=True, help="Base64 Ed25519 public key")
    p_ver.add_argument("--license", required=True, help="License token string or path to .lic file")
    p_ver.set_defaults(func=cmd_verify)

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
