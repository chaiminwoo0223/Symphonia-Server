// 참여에 성공하는 요청의 초당 도착 수를 단계마다 올려, 목표를 지키는 한계를 찾는 K6 스크립트다(#257).
// 한 모임에는 20명까지만 참여할 수 있어, setup에서 단계마다 필요한 만큼 모임을 미리 연다.
// 단계 안의 요청은 그 단계의 모임에 돌아가며 보낸다. 그래서 단계마다 참여자 수 분포(0~19명)가 같고, 초당 도착 수만 다르다.
// 스트레스 테스트는 prod와 같은 사양의 dev에서만 실행한다.
// 실행 방법은 k6/README.md를 참고한다.

import http from 'k6/http';
import { check, fail } from 'k6';
import exec from 'k6/execution';
import { dataOf, joinGathering, jsonHeaders, signAccessToken, uuidV4 } from './gathering.js';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const JWT_SECRET = __ENV.JWT_SECRET;
// 단계별 초당 도착 수다. dev 스파이크의 처리량(79 req/s, 대부분 거절)을 사이에 두도록 잡는다.
const STEPS = (__ENV.STEPS || '10,20,40,60,80,100').split(',').map(Number);
const STEP_SECONDS = Number(__ENV.STEP_SECONDS || 60);
// 앞 단계에서 밀린 요청이 다음 단계의 측정에 섞이지 않게 두는 간격이다.
const REST_SECONDS = 10;
// GatheringPolicy.MAX_PARTICIPANT_COUNT와 같은 값이다.
const MAX_PARTICIPANT_COUNT = 20;
// 모임 열기를 한 번에 보내는 수다.
const OPEN_BATCH_SIZE = 20;

// 단계에 필요한 모임 수다. 도착 수가 하나 더 나와도 상한을 넘지 않게 모임을 하나 더 둔다.
const GATHERING_COUNTS = STEPS.map((rate) => Math.ceil((rate * STEP_SECONDS) / MAX_PARTICIPANT_COUNT) + 1);

const scenarios = {};
// 오류가 계속 나면 한계를 넘은 것이므로 남은 단계를 실행하지 않는다.
const thresholds = {
    http_req_failed: [{ threshold: 'rate<0.1', abortOnFail: true, delayAbortEval: '10s' }],
};

STEPS.forEach((rate, index) => {
    const name = `rate_${rate}`;
    scenarios[name] = {
        executor: 'constant-arrival-rate',
        exec: 'join',
        rate,
        timeUnit: '1s',
        duration: `${STEP_SECONDS}s`,
        startTime: `${index * (STEP_SECONDS + REST_SECONDS)}s`,
        preAllocatedVUs: 20,
        maxVUs: 200,
        env: { STEP: String(index) },
    };
    // 임계값은 목표값이다. 스파이크 테스트의 참여 성공 기준과 같고, 측정값이 넘어도 완화하지 않는다.
    thresholds[`http_req_duration{scenario:${name}}`] = ['p(95)<1000'];
    thresholds[`http_req_failed{scenario:${name}}`] = ['rate<0.01'];
    thresholds[`dropped_iterations{scenario:${name}}`] = ['count==0'];
});

export const options = { scenarios, thresholds, setupTimeout: '5m' };

function openRequest(hostHeaders) {
    return [
        'POST',
        `${BASE_URL}/api/v1/gatherings`,
        JSON.stringify({ clientRequestId: uuidV4(), name: 'K6 스트레스 모임' }),
        hostHeaders,
    ];
}

export function setup() {
    if (!JWT_SECRET) {
        fail('JWT_SECRET 환경변수가 필요하다. k6 run -e JWT_SECRET=... 로 넘긴다.');
    }

    const hostHeaders = jsonHeaders({ Authorization: `Bearer ${signAccessToken()}` });
    const total = GATHERING_COUNTS.reduce((sum, count) => sum + count, 0);
    const joinTokens = [];
    while (joinTokens.length < total) {
        const size = Math.min(OPEN_BATCH_SIZE, total - joinTokens.length);
        http.batch(Array.from({ length: size }, () => openRequest(hostHeaders))).forEach((response) =>
            joinTokens.push(dataOf(response, 201, '모임 열기').joinToken),
        );
    }
    const { consentVersion } = dataOf(
        http.get(`${BASE_URL}/api/v1/gatherings/preview`, { headers: { 'X-Join-Token': joinTokens[0] } }),
        200,
        '참여 화면 조회',
    );

    return { joinTokens, consentVersion };
}

export async function join(data) {
    const step = Number(__ENV.STEP);
    const iteration = exec.scenario.iterationInTest;
    const first = GATHERING_COUNTS.slice(0, step).reduce((sum, count) => sum + count, 0);
    // 참여자마다 휴대폰과 구글 계정이 달라야 하므로, 앞 단계의 모임 자리를 모두 건너뛴 번호를 쓴다.
    const sequence = first * MAX_PARTICIPANT_COUNT + iteration;
    const joinToken = data.joinTokens[first + (iteration % GATHERING_COUNTS[step])];
    const response = await joinGathering(joinToken, data.consentVersion, sequence);

    check(response, { '참여 상태 코드는 201이다': (res) => res.status === 201 });
}
