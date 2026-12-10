#!/usr/bin/env bash
# CI only. Makes a throwaway CA and a server certificate for the minified smoke's local HTTPS
# fixture (the emulator reaches it at 10.0.2.2). The CA goes into the smoke build's resources
# (app/src/smoke/res/raw) so that build, and only that build, trusts it. Nothing is committed.
#
# usage: minified-smoke-certs.sh <work-dir> <repo-root>
set -euo pipefail

work=${1:?usage: minified-smoke-certs.sh <work-dir> <repo-root>}
repo=${2:?usage: minified-smoke-certs.sh <work-dir> <repo-root>}

mkdir -p "$work" "$repo/app/src/smoke/res/raw"
cd "$work"

openssl req -x509 -newkey rsa:2048 -nodes -keyout ca.key -out ca.pem -days 2 \
  -subj "/CN=GitLab Mobile smoke fixture CA" \
  -addext "basicConstraints=critical,CA:TRUE" \
  -addext "keyUsage=critical,keyCertSign,cRLSign" \
  -addext "subjectKeyIdentifier=hash"

openssl req -newkey rsa:2048 -nodes -keyout server.key -out server.csr -subj "/CN=10.0.2.2"

# Key identifiers: strict verifiers reject a leaf certificate without an Authority Key Identifier.
printf '%s\n' \
  'subjectAltName=IP:10.0.2.2,IP:127.0.0.1' \
  'basicConstraints=CA:FALSE' \
  'keyUsage=digitalSignature,keyEncipherment' \
  'extendedKeyUsage=serverAuth' \
  'subjectKeyIdentifier=hash' \
  'authorityKeyIdentifier=keyid,issuer' > server.ext

openssl x509 -req -in server.csr -CA ca.pem -CAkey ca.key -CAcreateserial \
  -out server.pem -days 2 -sha256 -extfile server.ext

cp ca.pem "$repo/app/src/smoke/res/raw/smoke_fixture_ca.pem"
echo "fixture CA written to app/src/smoke/res/raw/smoke_fixture_ca.pem; server certificate in $work"
