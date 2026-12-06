#!/usr/bin/env bash
# 부하 테스트에서 구글 ID 토큰을 서명할 임시 RSA 키와, 앱이 서명을 검증할 JWKS를 만든다.
# 사용법: test-jwks.sh <출력 디렉터리>
#   <출력 디렉터리>/private.pem        k6가 토큰을 서명하는 개인 키(PKCS#8)
#   <출력 디렉터리>/public/jwks.json   앱이 GOOGLE_JWKS_URI로 읽는 공개 키
# 키가 이미 있으면 다시 만들지 않는다. macOS와 Ubuntu에서 동작하며 openssl, jq, xxd가 필요하다.
set -euo pipefail

dir="${1:?사용법: test-jwks.sh <출력 디렉터리>}"
key="${dir}/private.pem"
jwks="${dir}/public/jwks.json"

[ -f "$key" ] && [ -f "$jwks" ] && exit 0

mkdir -p "${dir}/public"
umask 077
openssl genrsa -out "${dir}/private.tmp" 2048 2> /dev/null
# openssl 3은 PKCS#8로, LibreSSL은 PKCS#1로 쓰므로 PKCS#8로 통일한다. WebCrypto가 PKCS#8만 가져온다.
openssl pkcs8 -topk8 -nocrypt -in "${dir}/private.tmp" -out "$key"
rm -f "${dir}/private.tmp"

# JWK의 n은 모듈러스를 big-endian 바이트로 보고 base64url로 인코딩한 값이다.
modulus="$(openssl rsa -in "$key" -noout -modulus | sed 's/^Modulus=//')"
n="$(printf '%s' "$modulus" | xxd -r -p | base64 | tr -d '\n' | tr '+/' '-_' | tr -d '=')"

jq -n --arg n "$n" '{keys: [{kty: "RSA", use: "sig", alg: "RS256", kid: "loadtest", n: $n, e: "AQAB"}]}' > "$jwks"
# 앱 VM의 HTTP 서버와 k6를 실행하는 사용자가 읽는다. 키는 테스트 VM과 함께 사라지는 임시 키다.
chmod 644 "$key" "$jwks"
