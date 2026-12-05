package com.symphonia.notification.application.dto.result;

import com.symphonia.notification.domain.vo.PushResult;

public record SendNotificationResult(PushResult pushResult) {
    public static SendNotificationResult of(PushResult pushResult) {
        return new SendNotificationResult(pushResult);
    }
}
