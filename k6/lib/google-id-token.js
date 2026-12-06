// 부하 테스트에서 구글 로그인 없이 참여 요청의 googleIdToken을 만든다.
// 임시 개인 키(k6/test-jwks.sh가 만든다)로 RS256 서명하고, 앱은 GOOGLE_JWKS_URI가 가리키는 같은 키의 공개 키로 검증한다.
// 서명, iss, aud, exp 검증은 운영과 같은 코드가 한다. 앱의 검증을 우회하지 않는다.
// 실행 방법은 k6/README.md를 참고한다.

import encoding from 'k6/encoding';

const KEY_FILE = __ENV.GOOGLE_TEST_KEY_FILE;
const CLIENT_ID = __ENV.GOOGLE_CLIENT_ID;
// 앱의 oauth.google.issuers에 있는 값이다.
const ISSUER = 'https://accounts.google.com';
// test-jwks.sh가 JWKS에 넣는 kid와 같아야 한다.
const KEY_ID = 'loadtest';
const TOKEN_LIFETIME_SECONDS = 3600;

const privateKeyPem = KEY_FILE ? open(KEY_FILE) : undefined;

// VU마다 한 번만 가져온다.
let signingKey;

function pemToDer(pem) {
    const body = pem
        .replace(/-----BEGIN PRIVATE KEY-----/, '')
        .replace(/-----END PRIVATE KEY-----/, '')
        .replace(/\s+/g, '');
    return encoding.b64decode(body, 'std');
}

async function getSigningKey() {
    if (!signingKey) {
        signingKey = await crypto.subtle.importKey(
            'pkcs8',
            pemToDer(privateKeyPem),
            { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
            false,
            ['sign'],
        );
    }
    return signingKey;
}

function encodeJson(value) {
    return encoding.b64encode(JSON.stringify(value), 'rawurl');
}

// subject는 구글 계정의 sub다. 참여자마다 다른 값을 넘긴다.
export async function signGoogleIdToken(subject) {
    if (!privateKeyPem || !CLIENT_ID) {
        throw new Error(
            'GOOGLE_TEST_KEY_FILE과 GOOGLE_CLIENT_ID 환경변수가 필요하다. k6/README.md의 "구글 ID 토큰"을 참고한다.',
        );
    }

    const now = Math.floor(Date.now() / 1000);
    const header = encodeJson({ alg: 'RS256', typ: 'JWT', kid: KEY_ID });
    const payload = encodeJson({
        iss: ISSUER,
        aud: CLIENT_ID,
        sub: subject,
        // 앱이 로그인 정보를 만들 때 이메일과 닉네임이 비어 있으면 거절한다. 실제 구글 토큰도 두 값을 담는다.
        name: `K6 ${subject}`,
        email: `${subject}@k6.invalid`,
        iat: now,
        exp: now + TOKEN_LIFETIME_SECONDS,
    });
    const signingInput = `${header}.${payload}`;
    const signature = await crypto.subtle.sign(
        { name: 'RSASSA-PKCS1-v1_5' },
        await getSigningKey(),
        new TextEncoder().encode(signingInput),
    );

    return `${signingInput}.${encoding.b64encode(signature, 'rawurl')}`;
}
