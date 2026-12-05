package com.symphonia.notification.application.dto.result;

import java.util.List;

public record DeviceTokensResult(List<String> deviceTokens) {
    public static DeviceTokensResult of(List<String> deviceTokens) {
        return new DeviceTokensResult(deviceTokens);
    }
}
