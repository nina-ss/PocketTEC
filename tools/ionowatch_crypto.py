#!/usr/bin/env python3
"""IonoWatch recording encryption: create the team key pair, and decrypt shared recordings.

Requires:  pip install cryptography

  python3 tools/ionowatch_crypto.py keygen
      Creates an RSA-4096 key pair. The PRIVATE key is saved to ~/IonoWatch-keys/ (protected by a
      passphrase you choose, never inside this repository); the PUBLIC key is written into the
      app (app/src/main/res/raw/ionowatch_public_key.pem). Rebuild the app afterwards.
      Back up the private key and passphrase (e.g. in a password manager): without them,
      encrypted recordings can never be read. If they leak, make a new pair and ship a new app.

  python3 tools/ionowatch_crypto.py decrypt FILE.enc [FILE2.enc ...] [--key PATH] [--out-dir DIR]
      Decrypts recordings shared from the app, restoring the original file (e.g. ..._coarse.csv.gz),
      which then opens with pandas.read_csv().

File format: see RecordingEncryptor.java (magic "IONOWATCH-ENC", version 1, RSA-OAEP-SHA256
wrapped AES-256-GCM key, header authenticated as associated data).
"""
import argparse
import getpass
import hashlib
import os
import stat
import struct
import sys
from pathlib import Path

try:
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import padding, rsa
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
except ImportError:
    sys.exit("This script needs the 'cryptography' package:  pip install cryptography")

MAGIC = b"IONOWATCH-ENC"
VERSION = 1
REPO = Path(__file__).resolve().parent.parent
DEFAULT_PUBLIC = REPO / "app" / "src" / "main" / "res" / "raw" / "ionowatch_public_key.pem"
DEFAULT_KEY_DIR = Path.home() / "IonoWatch-keys"
DEFAULT_PRIVATE = DEFAULT_KEY_DIR / "ionowatch_private_key.pem"
OAEP = padding.OAEP(mgf=padding.MGF1(algorithm=hashes.SHA256()), algorithm=hashes.SHA256(), label=None)


def key_id(public_key):
    der = public_key.public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    return hashlib.sha256(der).digest()[:8]


def keygen(args):
    private_path = Path(args.private).expanduser()
    public_path = Path(args.public).expanduser()
    if private_path.exists():
        sys.exit(f"{private_path} already exists; refusing to overwrite an existing private key.")
    try:
        private_path.resolve().relative_to(REPO)
        sys.exit("Refusing to save the private key inside the repository.")
    except ValueError:
        pass

    if args.no_passphrase:
        encryption = serialization.NoEncryption()
    else:
        p1 = getpass.getpass("Choose a passphrase for the private key: ")
        if p1 != getpass.getpass("Repeat it: "):
            sys.exit("Passphrases don't match.")
        if len(p1) < 8:
            sys.exit("Use at least 8 characters.")
        encryption = serialization.BestAvailableEncryption(p1.encode())

    key = rsa.generate_private_key(public_exponent=65537, key_size=4096)
    private_path.parent.mkdir(parents=True, exist_ok=True)
    os.chmod(private_path.parent, stat.S_IRWXU)
    private_path.write_bytes(key.private_bytes(
        serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, encryption))
    os.chmod(private_path, stat.S_IRUSR | stat.S_IWUSR)
    public_path.parent.mkdir(parents=True, exist_ok=True)
    public_path.write_bytes(key.public_key().public_bytes(
        serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo))

    print(f"Private key: {private_path}  (back it up together with its passphrase!)")
    print(f"Public key:  {public_path}  (rebuild the app to include it)")
    print(f"Key id:      {key_id(key.public_key()).hex()}")


def load_private(path, passphrase_env):
    data = Path(path).expanduser().read_bytes()
    try:
        return serialization.load_pem_private_key(data, password=None)
    except TypeError:  # encrypted key
        pw = os.environ.get(passphrase_env) or getpass.getpass("Private key passphrase: ")
        return serialization.load_pem_private_key(data, password=pw.encode())


def decrypt_bytes(blob, private_key):
    """Returns (original_name, plaintext). Raises ValueError if the file isn't valid."""
    if not blob.startswith(MAGIC):
        raise ValueError("not an IonoWatch encrypted file")
    pos = len(MAGIC)
    version = blob[pos]; pos += 1
    if version != VERSION:
        raise ValueError(f"unsupported format version {version}")
    kid = blob[pos:pos + 8]; pos += 8
    if kid != key_id(private_key.public_key()):
        raise ValueError(f"encrypted for a different key (key id {kid.hex()})")
    (name_len,) = struct.unpack(">H", blob[pos:pos + 2]); pos += 2
    name = blob[pos:pos + name_len].decode("utf-8"); pos += name_len
    (wrapped_len,) = struct.unpack(">H", blob[pos:pos + 2]); pos += 2
    wrapped = blob[pos:pos + wrapped_len]; pos += wrapped_len
    nonce = blob[pos:pos + 12]; pos += 12
    aad = blob[:pos]
    aes_key = private_key.decrypt(wrapped, OAEP)
    return os.path.basename(name), AESGCM(aes_key).decrypt(nonce, blob[pos:], aad)


def decrypt(args):
    key = load_private(args.key, "IONOWATCH_KEY_PASSPHRASE")
    failed = 0
    for f in args.files:
        src = Path(f)
        try:
            name, data = decrypt_bytes(src.read_bytes(), key)
        except Exception as e:  # noqa: BLE001 - report and continue with the next file
            print(f"{src}: FAILED ({e or type(e).__name__})")
            failed += 1
            continue
        out_dir = Path(args.out_dir or src.parent)
        out_dir.mkdir(parents=True, exist_ok=True)
        out = out_dir / name
        if out.exists():
            out = out.with_name("decrypted_" + out.name)
        out.write_bytes(data)
        print(f"{src} -> {out}")
    sys.exit(1 if failed else 0)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="cmd", required=True)
    k = sub.add_parser("keygen", help="create the team key pair")
    k.add_argument("--private", default=str(DEFAULT_PRIVATE), help="where to save the private key")
    k.add_argument("--public", default=str(DEFAULT_PUBLIC), help="where to write the public key")
    k.add_argument("--no-passphrase", action="store_true", help="don't protect the private key (not recommended)")
    k.set_defaults(func=keygen)
    d = sub.add_parser("decrypt", help="decrypt shared recordings")
    d.add_argument("files", nargs="+")
    d.add_argument("--key", default=str(DEFAULT_PRIVATE), help="private key file")
    d.add_argument("--out-dir", help="where to write decrypted files (default: next to each file)")
    d.set_defaults(func=decrypt)
    args = p.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
