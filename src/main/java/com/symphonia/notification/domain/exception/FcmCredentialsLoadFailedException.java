package com.symphonia.notification.domain.exception;

import com.symphonia.common.exception.InternalServerException;
import com.symphonia.notification.domain.error.NotificationErrorCode;

public class FcmCredentialsLoadFailedException extends InternalServerException {
    public FcmCredentialsLoadFailedException() {
        super(NotificationErrorCode.FCM_CREDENTIALS_LOAD_FAILED);
    }
}
