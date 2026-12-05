package com.symphonia.notification.presentation.api;

import com.symphonia.common.response.StandardResponse;
import com.symphonia.notification.presentation.DeviceTokenEndpoints;
import com.symphonia.notification.presentation.dto.request.RegisterDeviceTokenRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Device Token API", description = "알림 기기 토큰 API")
public interface DeviceTokenApi {
    @PutMapping(DeviceTokenEndpoints.REGISTER)
    @Operation(
            summary = "기기 토큰 등록",
            description =
                    "알림을 받을 기기의 FCM 등록 토큰을 저장합니다. 로그인했을 때와 토큰이 갱신됐을 때 호출합니다."
                            + " 같은 토큰을 다른 회원이 등록하면 소유 회원이 바뀝니다.")
    ResponseEntity<StandardResponse<Void>> register(
            @AuthenticationPrincipal String memberId,
            @Valid @RequestBody RegisterDeviceTokenRequest request);
}
