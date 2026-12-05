package com.symphonia.auth.presentation.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

// 로그아웃은 어떤 토큰이 와도 204를 반환하므로 토큰은 비어 있거나 길이 검증 없이 받는다.
public record LogoutRequest(
        @Schema(description = "리프레시 토큰", nullable = true) String refreshToken,
        @Schema(description = "이 기기의 FCM 등록 토큰. 보내면 삭제합니다.", nullable = true) String deviceToken) {}
