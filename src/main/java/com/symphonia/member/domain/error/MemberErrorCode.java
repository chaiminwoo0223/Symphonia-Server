package com.symphonia.member.domain.error;

import com.symphonia.common.exception.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@RequiredArgsConstructor
public enum MemberErrorCode implements ErrorCode {
    // 400
    CONSENT_REQUIRED(HttpStatus.BAD_REQUEST, "이용약관과 개인정보 처리방침 동의가 필요합니다."),
    OUTDATED_CONSENT_VERSION(HttpStatus.BAD_REQUEST, "약관이 바뀌었습니다. 가입 화면을 다시 불러와 주세요."),
    ADULT_CONFIRMATION_REQUIRED(HttpStatus.BAD_REQUEST, "성인 확인이 필요합니다."),

    // 404
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 멤버를 찾을 수 없습니다."),

    // 409
    MEMBER_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 회원가입된 멤버입니다."),
    ;

    private final HttpStatus status;
    private final String message;

    @Override
    public HttpStatus getStatus() {
        return status;
    }

    @Override
    public String getCode() {
        return name();
    }

    @Override
    public String getMessage() {
        return message;
    }
}
