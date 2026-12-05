package com.symphonia.notification.application.usecase;

import com.symphonia.notification.application.dto.result.DeviceTokensResult;

public interface GetDeviceTokensUseCase {
    DeviceTokensResult getByMemberId(Long memberId);
}
