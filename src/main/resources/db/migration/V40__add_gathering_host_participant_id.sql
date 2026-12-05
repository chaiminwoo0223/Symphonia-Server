-- 모임장이 직접 참여한 참여자 id다(#249). 모임장이 결제자일 때 송금 알림을 보내는 데 쓴다. 기존 모임과 QR로 참여한 모임장은 NULL이다.
-- participant가 gathering을 참조하므로 서로 참조하지 않게 FK를 걸지 않는다. 참여자를 제거하거나 철회하면 애플리케이션이 NULL로 바꾼다.
ALTER TABLE gathering ADD COLUMN host_participant_id BIGINT;
