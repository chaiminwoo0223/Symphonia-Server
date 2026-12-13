-- 가입할 때 동의한 약관의 버전과 시각이다. 이전 버전의 가입과 기존 회원을 위해 NULL을 허용한다.
ALTER TABLE member ADD COLUMN consent_version VARCHAR(20);
ALTER TABLE member ADD COLUMN consented_at TIMESTAMP(6);
