#!/bin/bash
# Makes a certificate for the stand-ins of ci/world.js, and an authority that has signed it. Only debug builds trust that authority, and its key
# is thrown away at once. Usage: ci/tls.sh FOLDER, where world.pem is put. Everything here lives for one run of the tests.
set -e
OUT=$1
TRUST=$(dirname "$0")/../app/src/debug/res/raw
WORK=$(mktemp -d)
mkdir -p "$OUT" "$TRUST"
openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=PrintNest test phones only" -addext "basicConstraints=critical,CA:TRUE" -addext "keyUsage=critical,keyCertSign,cRLSign" -keyout "$WORK/ca.key" -out "$TRUST/test_ca.pem" 2> /dev/null
openssl req -newkey rsa:2048 -nodes -subj "/CN=10.0.2.2" -keyout "$WORK/world.key" -out "$WORK/world.csr" 2> /dev/null
printf 'subjectAltName=IP:10.0.2.2,IP:127.0.0.1,DNS:localhost\nbasicConstraints=CA:FALSE\nkeyUsage=digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\n' > "$WORK/world.ext"
openssl x509 -req -in "$WORK/world.csr" -CA "$TRUST/test_ca.pem" -CAkey "$WORK/ca.key" -CAserial "$WORK/ca.srl" -CAcreateserial -days 365 -extfile "$WORK/world.ext" -out "$WORK/world.crt" 2> /dev/null
cat "$WORK/world.key" "$WORK/world.crt" > "$OUT/world.pem"
rm -rf "$WORK"
echo "The test certificate is in $OUT/world.pem"
