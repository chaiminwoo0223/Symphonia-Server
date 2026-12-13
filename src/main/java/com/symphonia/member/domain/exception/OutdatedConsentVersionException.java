package com.symphonia.member.domain.exception;

import com.symphonia.common.exception.BadRequestException;
import com.symphonia.member.domain.error.MemberErrorCode;

public class OutdatedConsentVersionException extends BadRequestException {
    public OutdatedConsentVersionException() {
        super(MemberErrorCode.OUTDATED_CONSENT_VERSION);
    }
}
