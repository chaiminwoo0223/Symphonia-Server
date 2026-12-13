package com.symphonia.auth.presentation.dto.request;

import com.symphonia.auth.application.dto.command.SignupCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank @Size(max = 20) @Schema(description = "소셜 로그인 제공자 (kakao, google)")
                String provider,
        @NotBlank @Size(max = 4096) @Schema(description = "소셜 SDK 토큰 (카카오는 액세스 토큰, 구글은 ID 토큰)")
                String token,
        @Schema(description = "이용약관과 개인정보 처리방침 동의 여부") boolean consentAgreed,
        @NotBlank @Schema(description = "약관 버전 조회에서 받은 값") String consentVersion,
        @Schema(description = "만 19세 이상인지 본인이 확인했는지 여부") boolean adultConfirmed) {
    public SignupCommand toCommand(String ip) {
        return new SignupCommand(
                provider, token, consentAgreed, consentVersion, adultConfirmed, ip);
    }
}
