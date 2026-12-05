package com.symphonia.notification.application.dto.command;

public record RegisterDeviceTokenCommand(Long memberId, String deviceToken) {
    public static RegisterDeviceTokenCommand of(Long memberId, String deviceToken) {
        return new RegisterDeviceTokenCommand(memberId, deviceToken);
    }
}
