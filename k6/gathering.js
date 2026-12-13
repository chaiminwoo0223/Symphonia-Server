// gathering 도메인에서 모임 참여(POST /api/v1/participants)와 분담금 조회(GET /api/v1/shares)를 동시에 요청하는 K6 스크립트다.
// 두 API 모두 모임을 읽을 때 참여자 전원의 이름과 휴대폰을 복호화하므로, 참여자가 늘어나는 동안의 응답 시간을 측정한다(#125).
// 개선 전후를 비교할 수 있게 두 요청 모두 앱이 포화하지 않는 고정 요청률로 보낸다(#263).
// 모임 열기는 회원 JWT가 필요하다. 로그인은 소셜 SDK 토큰이 있어야 해서 setup에서 JWT_SECRET으로 액세스 토큰을 직접 서명한다.
// 실행 방법은 k6/README.md를 참고한다.

import http from 'k6/http';
import { check, fail } from 'k6';
import crypto from 'k6/crypto';
import encoding from 'k6/encoding';
import exec from 'k6/execution';
import { signGoogleIdToken } from './lib/google-id-token.js';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const JWT_SECRET = __ENV.JWT_SECRET;

// 초당 도착하는 요청 수다. 앱이 포화하지 않는 값이어야 응답 시간이 대기 시간에 가려지지 않는다.
const JOIN_RATE = Number(__ENV.JOIN_RATE || 5);
const SHARES_RATE = Number(__ENV.SHARES_RATE || 50);
const DURATION_SECONDS = 60;
// 모임 하나에 처음부터 있는 참여자 수다.
const INITIAL_PARTICIPANT_COUNT = 10;
// GatheringPolicy.MAX_PARTICIPANT_COUNT와 같은 값이다.
const MAX_PARTICIPANT_COUNT = 20;
// 참여를 모임마다 돌아가며 보낸다. 도착 수가 하나 더 나와도 상한을 넘지 않게 모임을 하나 더 둔다.
const GATHERING_COUNT =
    Math.ceil((JOIN_RATE * DURATION_SECONDS) / (MAX_PARTICIPANT_COUNT - INITIAL_PARTICIPANT_COUNT)) + 1;
// host_member_id는 member를 FK로 참조하지 않아, 서명한 토큰의 회원 id만 있으면 모임을 열 수 있다.
const HOST_MEMBER_ID = '1';

export const options = {
    scenarios: {
        // 두 시나리오를 같은 시간 동안 실행해, 분담금 조회가 모두 참여자가 늘어나는 동안 일어나게 한다.
        join: {
            executor: 'constant-arrival-rate',
            exec: 'join',
            rate: JOIN_RATE,
            timeUnit: '1s',
            duration: `${DURATION_SECONDS}s`,
            preAllocatedVUs: 20,
            maxVUs: 100,
        },
        shares: {
            executor: 'constant-arrival-rate',
            exec: 'getShares',
            rate: SHARES_RATE,
            timeUnit: '1s',
            duration: `${DURATION_SECONDS}s`,
            preAllocatedVUs: 20,
            maxVUs: 100,
        },
    },
    thresholds: {
        'http_req_failed{scenario:join}': ['rate<0.01'],
        'http_req_failed{scenario:shares}': ['rate<0.01'],
        'http_req_duration{scenario:join}': ['p(95)<500'],
        'dropped_iterations{scenario:join}': ['count==0'],
        'http_req_duration{scenario:shares}': ['p(95)<300', 'p(99)<800'],
        'dropped_iterations{scenario:shares}': ['count==0'],
        'checks{scenario:shares}': ['rate==1'],
    },
    setupTimeout: '5m',
};

export function signAccessToken() {
    const header = encoding.b64encode(JSON.stringify({ alg: 'HS256', typ: 'JWT' }), 'rawurl');
    const now = Math.floor(Date.now() / 1000);
    const payload = encoding.b64encode(
        JSON.stringify({ sub: HOST_MEMBER_ID, role: 'ROLE_MEMBER', iat: now, exp: now + 3600 }),
        'rawurl',
    );
    const signature = crypto.hmac('sha256', JWT_SECRET, `${header}.${payload}`, 'base64rawurl');
    return `${header}.${payload}.${signature}`;
}

// 모임 id가 경로에 들어가는 요청은 name 태그를 고정한다. 기본 name은 URL이라 값이 늘어나면 활성 시리즈가 늘어난다.
function named(params, name) {
    return Object.assign({}, params, { tags: { name } });
}

export function jsonHeaders(extraHeaders) {
    return { headers: Object.assign({ 'Content-Type': 'application/json' }, extraHeaders) };
}

export function dataOf(response, expectedStatus, step) {
    if (response.status !== expectedStatus) {
        fail(`${step} 실패: ${response.status} ${response.body}`);
    }
    return response.json().data;
}

// 모임 열기와 정산 건 기록 요청마다 새 요청 id가 필요하다. 요청 id의 형식만 UUID라 난수로 만든 v4 형식을 쓴다.
export function uuidV4() {
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
        const random = Math.floor(Math.random() * 16);
        return (char === 'x' ? random : (random & 0x3) | 0x8).toString(16);
    });
}

// 휴대폰은 모임 안에서 중복되지 않아야 하므로 순번으로 번호를 만든다.
function phoneNumberOf(sequence) {
    return `010${String(sequence).padStart(8, '0')}`;
}

// 참여자마다 다른 구글 계정(sub)의 ID 토큰을 보낸다. 서명은 k6/lib/google-id-token.js를 참고한다.
export async function joinGathering(joinToken, consentVersion, sequence) {
    const googleIdToken = await signGoogleIdToken(`k6-participant-${sequence}`);

    return http.post(
        `${BASE_URL}/api/v1/participants`,
        JSON.stringify({
            googleIdToken,
            name: `참여자${sequence}`,
            phoneNumber: phoneNumberOf(sequence),
            consentAgreed: true,
            consentVersion,
        }),
        jsonHeaders({ 'X-Join-Token': joinToken }),
    );
}

// 모임을 열고 참여자를 채운 뒤, 모임장이 첫 참여자를 결제자로 지정해 참여자 전원의 정산 건을 기록한다.
async function openSettledGathering(hostHeaders, firstSequence) {
    const { gatheringId, joinToken } = dataOf(
        http.post(
            `${BASE_URL}/api/v1/gatherings`,
            JSON.stringify({ clientRequestId: uuidV4(), name: 'K6 측정 모임' }),
            hostHeaders,
        ),
        201,
        '모임 열기',
    );
    const { consentVersion } = dataOf(
        http.get(`${BASE_URL}/api/v1/gatherings/preview`, { headers: { 'X-Join-Token': joinToken } }),
        200,
        '참여 화면 조회',
    );

    const participants = [];
    for (let index = 0; index < INITIAL_PARTICIPANT_COUNT; index++) {
        const response = await joinGathering(joinToken, consentVersion, firstSequence + index);
        participants.push(dataOf(response, 201, '참여'));
    }

    const form = dataOf(
        http.get(
            `${BASE_URL}/api/v1/gatherings/${gatheringId}/settlements/form`,
            named(hostHeaders, 'GET /api/v1/gatherings/{id}/settlements/form'),
        ),
        200,
        '기록 화면 조회',
    );
    dataOf(
        http.post(
            `${BASE_URL}/api/v1/gatherings/${gatheringId}/settlements`,
            JSON.stringify({
                clientRequestId: uuidV4(),
                payerParticipantId: participants[0].id,
                roundId: form.rounds[0].id,
                totalAmount: INITIAL_PARTICIPANT_COUNT * 31250,
                participantIds: participants.map((participant) => participant.id),
                fixedAmounts: [],
            }),
            named(hostHeaders, 'POST /api/v1/gatherings/{id}/settlements'),
        ),
        201,
        '정산 건 기록',
    );

    return {
        joinToken,
        consentVersion,
        // 결제자는 보낼 분담금이 없으므로 결제자를 뺀 참여자의 링크 토큰으로 조회한다.
        linkTokens: participants.slice(1).map((participant) => participant.linkToken),
    };
}

export async function setup() {
    if (!JWT_SECRET) {
        fail('JWT_SECRET 환경변수가 필요하다. k6 run -e JWT_SECRET=... 로 넘긴다.');
    }

    const hostHeaders = jsonHeaders({ Authorization: `Bearer ${signAccessToken()}` });
    const gatherings = [];
    for (let index = 0; index < GATHERING_COUNT; index++) {
        gatherings.push(await openSettledGathering(hostHeaders, index * INITIAL_PARTICIPANT_COUNT));
    }

    return {
        joinTargets: gatherings.map(({ joinToken, consentVersion }) => ({ joinToken, consentVersion })),
        linkTokens: gatherings.flatMap((gathering) => gathering.linkTokens),
    };
}

export async function join(data) {
    const iteration = exec.scenario.iterationInTest;
    const { joinToken, consentVersion } = data.joinTargets[iteration % data.joinTargets.length];
    // setup에서 쓴 순번 뒤의 번호를 써, 휴대폰과 구글 계정이 겹치지 않게 한다.
    const sequence = GATHERING_COUNT * INITIAL_PARTICIPANT_COUNT + iteration;
    const response = await joinGathering(joinToken, consentVersion, sequence);

    check(response, {
        '참여 상태 코드는 201이다': (res) => res.status === 201,
    });
}

export function getShares(data) {
    const linkToken = data.linkTokens[Math.floor(Math.random() * data.linkTokens.length)];
    const response = http.get(`${BASE_URL}/api/v1/shares`, { headers: { 'X-Link-Token': linkToken } });

    check(response, {
        '분담금 조회 상태 코드는 200이다': (res) => res.status === 200,
        '결제자 묶음이 하나다': (res) => res.status === 200 && res.json().data.payers.length === 1,
    });
}
