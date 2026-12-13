package com.symphonia.member.domain.exception;

import com.symphonia.common.exception.BadRequestException;
import com.symphonia.member.domain.error.MemberErrorCode;

public class AdultConfirmationRequiredException extends BadRequestException {
    public AdultConfirmationRequiredException() {
        super(MemberErrorCode.ADULT_CONFIRMATION_REQUIRED);
    }
}
