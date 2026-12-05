-- 알림을 보낼 회원 기기의 FCM 등록 토큰이다. 토큰은 기기 하나를 가리키므로 기본 키로 두고, 다른 계정이 같은 토큰을 등록하면 소유 회원을 바꾼다.
-- 회원은 다른 도메인이라 FK를 걸지 않는다.
CREATE TABLE device_token (
    token     VARCHAR(1024) NOT NULL,
    member_id BIGINT        NOT NULL,
    CONSTRAINT pk_device_token PRIMARY KEY (token)
);

CREATE INDEX ix_device_token_member_id ON device_token (member_id);
