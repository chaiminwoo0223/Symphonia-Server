package com.symphonia.member.domain.exception;

import com.symphonia.common.exception.BadRequestException;
import com.symphonia.member.domain.error.MemberErrorCode;

public class ConsentRequiredException extends BadRequestException {
    public ConsentRequiredException() {
        super(MemberErrorCode.CONSENT_REQUIRED);
    }
}
