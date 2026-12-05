package com.symphonia.notification.presentation.controller;

import com.symphonia.common.response.StandardResponse;
import com.symphonia.notification.application.usecase.RegisterDeviceTokenUseCase;
import com.symphonia.notification.presentation.api.DeviceTokenApi;
import com.symphonia.notification.presentation.dto.request.RegisterDeviceTokenRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DeviceTokenController implements DeviceTokenApi {
    private final RegisterDeviceTokenUseCase registerDeviceTokenUseCase;

    @Override
    public ResponseEntity<StandardResponse<Void>> register(
            String memberId, RegisterDeviceTokenRequest request) {
        registerDeviceTokenUseCase.register(request.toCommand(Long.parseLong(memberId)));

        return ResponseEntity.status(HttpStatus.NO_CONTENT)
                .body(StandardResponse.success(HttpStatus.NO_CONTENT));
    }
}
