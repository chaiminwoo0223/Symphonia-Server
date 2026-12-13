package com.symphonia.member.presentation.dto.response;

import com.symphonia.member.application.dto.result.ConsentVersionResult;
import io.swagger.v3.oas.annotations.media.Schema;

public record ConsentVersionResponse(
        @Schema(description = "가입할 때 함께 보낼 약관 버전") String consentVersion) {
    public static ConsentVersionResponse from(ConsentVersionResult result) {
        return new ConsentVersionResponse(result.consentVersion());
    }
}
