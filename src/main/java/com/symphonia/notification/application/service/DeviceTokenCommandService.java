package com.symphonia.notification.application.service;

import com.symphonia.common.annotation.CommandService;
import com.symphonia.notification.application.dto.command.RegisterDeviceTokenCommand;
import com.symphonia.notification.application.usecase.DeleteDeviceTokenUseCase;
import com.symphonia.notification.application.usecase.DeleteMemberDeviceTokensUseCase;
import com.symphonia.notification.application.usecase.RegisterDeviceTokenUseCase;
import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;

@CommandService
@RequiredArgsConstructor
public class DeviceTokenCommandService
        implements RegisterDeviceTokenUseCase,
                DeleteDeviceTokenUseCase,
                DeleteMemberDeviceTokensUseCase {
    private final DeviceTokenRepository deviceTokenRepository;

    @Override
    public void register(RegisterDeviceTokenCommand command) {
        deviceTokenRepository.save(command.deviceToken(), command.memberId());
    }

    @Override
    public void delete(String deviceToken) {
        deviceTokenRepository.delete(deviceToken);
    }

    @Override
    public void deleteAllOfMember(Long memberId) {
        deviceTokenRepository.deleteAllByMemberId(memberId);
    }
}
