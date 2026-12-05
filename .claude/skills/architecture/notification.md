# notification 알림 규칙

`architecture` 스킬의 하위 문서다. 언제 읽는지는 `SKILL.md`의 하위 문서 표를 참고한다. 근거, 택하지 않은 안, 재검토 조건은 `docs/decisions/notification.md`에 있다.

## 의존 방향

- 의존 방향은 `notification`에서 다른 도메인으로만 향한다.

## 기기 토큰

- 기기 토큰은 `PUT /api/v1/device-tokens`(JWT)로 등록한다. 같은 토큰을 다른 회원이 등록하면 소유 회원을 바꾼다.
- 로그아웃 요청이 담은 기기 토큰과 탈퇴한 회원의 기기 토큰은 `BEFORE_COMMIT` 리스너로 지운다.

## 송금 알림과 발송

- 송금 알림은 "보냈어요"로 분담금 상태가 바뀌고 모임장이 결제자일 때만 보낸다. `AFTER_COMMIT` 리스너가 `notificationExecutor`에서 비동기로 보낸다.
- `notificationExecutor`는 스레드 수와 대기열을 제한하고, 대기열이 가득 차면 버리고 로그를 남긴다. 요청 스레드가 대신 보내지 않는다.
- 발송은 트랜잭션 밖에서 회원의 모든 기기에 하고, 만료 응답을 받은 토큰은 지운다.
- 알림과 로그에 참여자 이름, 금액, 기기 토큰을 담지 않는다. 알림에는 모임 이름만 담는다.

## 마감 임박 알림

- 마감 임박 알림은 마감까지 24시간 이하이고, 참여자가 2명 이상이며, 취소하지 않은 정산 건이 없는 모임의 모임장에게 보낸다. 12시간 이하로 남았으면 12시간 알림만 보낸다.
- 발송 전에 `closing_reminder`를 선점해 커밋한다. 성공하면 발송 시각을 남기고, 확실한 실패면 선점을 지우고, 결과를 알 수 없으면 남긴다.
- 기기 토큰이 없는 모임장의 모임과 이미 선점한 알림을 거른 뒤에 한 주기 건수를 제한한다.
- 모임 삭제와 파기 때의 발송 기록 삭제는 `GatheringPurgedEvent`의 `BEFORE_COMMIT` 리스너로 한다.

## FCM 발송

- 실제 발송은 `notification.fcm.enabled=true`일 때 FCM HTTP v1 API로 하고, 아니면 로그만 남긴다. dev와 prod는 설정 파일에서 켠다.
- 연결 실패와 FCM의 오류 응답은 실패, 보낸 뒤 응답을 받지 못하면 알 수 없음이다. `UNREGISTERED`인 404만 만료로 본다.
- Android 채널 id와 태그 접두어는 `shares-sent`, `recording-closing`이다. data에는 알림 종류와 모임 id만 담는다.
- 마감 임박 알림의 유효 시간(TTL)은 12시간이고, 송금 알림은 FCM 기본값을 쓴다.
- 보낸 알림은 `symphonia.notification.sent` 카운터에 `type` 라벨로 센다.

