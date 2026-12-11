// 추천 요청의 초당 도착 수를 단계마다 올려, 목표를 지키는 한계를 찾는 K6 스크립트다(#257).
// 단계마다 시나리오를 나눠 요약에 단계별 p95, p99, 오류율, 누락 수가 남게 한다. 모든 임계값을 통과한 마지막 단계가 한계다.
// 요청 구성은 recommend.js와 같다. 스트레스 테스트는 prod와 같은 사양의 dev에서만 실행한다.
// 실행 방법은 k6/README.md를 참고한다.

import http from 'k6/http';
import { check } from 'k6';
import { buildQueryString } from './recommend.js';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
// 단계별 초당 도착 수다. dev 기준선의 처리량(53~84 req/s) 아래에서 시작해 두 배 가까이까지 올린다.
const STEPS = (__ENV.STEPS || '25,50,75,100,125,150').split(',').map(Number);
const STEP_SECONDS = Number(__ENV.STEP_SECONDS || 60);
// 앞 단계에서 밀린 요청이 다음 단계의 측정에 섞이지 않게 두는 간격이다.
const REST_SECONDS = 10;

const scenarios = {};
// 오류가 계속 나면 한계를 넘은 것이므로 남은 단계를 실행하지 않는다.
const thresholds = {
    http_req_failed: [{ threshold: 'rate<0.1', abortOnFail: true, delayAbortEval: '10s' }],
};

STEPS.forEach((rate, index) => {
    const name = `rate_${rate}`;
    scenarios[name] = {
        executor: 'constant-arrival-rate',
        rate,
        timeUnit: '1s',
        duration: `${STEP_SECONDS}s`,
        startTime: `${index * (STEP_SECONDS + REST_SECONDS)}s`,
        preAllocatedVUs: 20,
        maxVUs: 300,
    };
    // 임계값은 recommend.js의 목표값이다. 측정값이 넘어도 완화하지 않는다.
    thresholds[`http_req_duration{scenario:${name}}`] = ['p(95)<300', 'p(99)<800'];
    thresholds[`http_req_failed{scenario:${name}}`] = ['rate<0.01'];
    thresholds[`dropped_iterations{scenario:${name}}`] = ['count==0'];
});

export const options = { scenarios, thresholds };

export default function () {
    const response = http.get(`${BASE_URL}/api/v1/pairings/recommendations?${buildQueryString()}`, {
        tags: { name: 'GET /api/v1/pairings/recommendations' },
    });

    check(response, { '상태 코드는 200이다': (res) => res.status === 200 });
}
