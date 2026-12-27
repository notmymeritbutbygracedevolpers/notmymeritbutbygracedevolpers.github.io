"""Looks into the finished APK for code that decides about certificates. Only the app's own check for printers may be there. Usage: trust_check.py APK"""
import sys
import dex

DECIDES = {"Ljavax/net/ssl/X509TrustManager;", "Ljavax/net/ssl/X509ExtendedTrustManager;", "Ljavax/net/ssl/HostnameVerifier;"}
LEAST = 20  # A check that lets everybody pass has only a few instructions.

found = [(name, bases, methods) for name, bases, methods in dex.classes(sys.argv[1]) if bases & DECIDES]
for name, bases, methods in found:
    print("decides about certificates:", name, sorted(bases & DECIDES), methods)
if len(found) != 1 or max([size for method, size in found[0][2].items() if method.startswith("checkServerTrusted(")], default=0) < LEAST:
    raise SystemExit("Something other than the app's own check decides about certificates")
print("TRUST CHECK PASSED")
