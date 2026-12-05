# notification 알림 규칙

`architecture` 스킬의 하위 문서다. 언제 읽는지는 `SKILL.md`의 하위 문서 표를 참고한다. 근거, 택하지 않은 안, 재검토 조건은 `docs/decisions/notification.md`에 있다.

## 의존 방향

- 의존 방향은 `notification`에서 다른 도메인으로만 향한다.

## 기기 토큰

- 기기 토큰은 `PUT /api/v1/device-tokens`(JWT)로 등록한다. 같은 토큰을 다른 회원이 등록하면 소유 회원을 바꾼다.
- 로그아웃 요청이 담은 기기 토큰과 탈퇴한 회원의 기기 토큰은 `BEFORE_COMMIT` 리스너로 지운다.
