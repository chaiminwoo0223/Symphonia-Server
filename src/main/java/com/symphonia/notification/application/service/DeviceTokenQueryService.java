package com.symphonia.notification.application.service;

import com.symphonia.common.annotation.QueryService;
import com.symphonia.notification.application.dto.result.DeviceTokensResult;
import com.symphonia.notification.application.usecase.GetDeviceTokensUseCase;
import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;

@QueryService
@RequiredArgsConstructor
public class DeviceTokenQueryService implements GetDeviceTokensUseCase {
    private final DeviceTokenRepository deviceTokenRepository;

    @Override
    public DeviceTokensResult getByMemberId(Long memberId) {
        return DeviceTokensResult.of(deviceTokenRepository.findAllByMemberId(memberId));
    }
}
