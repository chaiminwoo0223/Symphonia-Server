-- 회원당 기기 토큰 수의 상한을 넘으면 오래전에 등록한 토큰부터 지우므로, 마지막으로 등록한 시각을 남긴다.
ALTER TABLE device_token ADD COLUMN registered_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
