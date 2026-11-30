"""Crea la chiave di firma dell'APK a partire da un segreto (GitHub Secret FIRMA_APK).
Stesso segreto -> stessa chiave e stesso certificato, sempre: così ogni nuova versione si installa
come AGGIORNAMENTO della precedente, senza disinstallare. Il segreto non sta mai nel codice."""
import datetime as dt
import hashlib
import sys

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.serialization import pkcs12
from cryptography.x509.oid import NameOID

segreto, uscita, password = sys.argv[1], sys.argv[2], sys.argv[3]
n = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551       # ordine della curva P-256
d = int.from_bytes(hashlib.sha512(("tutor-trading-apk|" + segreto).encode()).digest(), "big") % (n - 1) + 1
chiave = ec.derive_private_key(d, ec.SECP256R1())
nome = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "Tutor Trading"), x509.NameAttribute(NameOID.COUNTRY_NAME, "IT")])
cert = (x509.CertificateBuilder().subject_name(nome).issuer_name(nome).public_key(chiave.public_key())
        .serial_number(int(hashlib.sha256(str(d).encode()).hexdigest()[:30], 16))
        .not_valid_before(dt.datetime(2026, 1, 1, tzinfo=dt.timezone.utc))
        .not_valid_after(dt.datetime(2076, 1, 1, tzinfo=dt.timezone.utc))
        .sign(chiave, hashes.SHA256(), ecdsa_deterministic=True))
with open(uscita, "wb") as f:
    f.write(pkcs12.serialize_key_and_certificates(b"tutor", chiave, cert, None,
                                                  serialization.BestAvailableEncryption(password.encode())))
print("impronta certificato:", cert.fingerprint(hashes.SHA256()).hex()[:16])
