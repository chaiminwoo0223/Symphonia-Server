-- 기록 마감 임박 알림의 발송 기록이다(#249). 보내기 전에 행을 넣어 선점하고, 보내면 sent_at을 채운다.
-- 확실히 실패하면 행을 지워 다시 보내고, 결과를 알 수 없으면 sent_at이 빈 행이 남아 다시 보내지 않는다.
-- 기본 키가 마감 시각을 포함하므로 기록 기간을 연장한 모임은 새 마감 시각으로 다시 보낸다.
-- 모임은 다른 도메인이라 FK를 걸지 않는다. 기본 키의 선두 컬럼이 gathering_id라서 삭제용 인덱스를 따로 두지 않는다.
CREATE TABLE closing_reminder (
    gathering_id        BIGINT       NOT NULL,
    recording_closes_at TIMESTAMP(6) NOT NULL,
    type                VARCHAR(255) NOT NULL,
    claimed_at          TIMESTAMP(6) NOT NULL,
    sent_at             TIMESTAMP(6),
    CONSTRAINT pk_closing_reminder PRIMARY KEY (gathering_id, recording_closes_at, type),
    CONSTRAINT ck_closing_reminder_type
        CHECK (type IN ('RECORDING_CLOSES_IN_24_HOURS', 'RECORDING_CLOSES_IN_12_HOURS'))
);
