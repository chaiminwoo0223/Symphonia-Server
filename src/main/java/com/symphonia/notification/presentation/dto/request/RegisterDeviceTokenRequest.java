package com.symphonia.notification.presentation.dto.request;

import com.symphonia.notification.application.dto.command.RegisterDeviceTokenCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterDeviceTokenRequest(
        @NotBlank @Size(max = 1024) @Schema(description = "FCM 등록 토큰") String deviceToken) {
    public RegisterDeviceTokenCommand toCommand(Long memberId) {
        return RegisterDeviceTokenCommand.of(memberId, deviceToken);
    }
}
