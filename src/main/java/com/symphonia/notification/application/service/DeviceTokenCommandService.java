package com.symphonia.notification.application.service;

import com.symphonia.common.annotation.CommandService;
import com.symphonia.notification.application.dto.command.RegisterDeviceTokenCommand;
import com.symphonia.notification.application.usecase.DeleteDeviceTokenUseCase;
import com.symphonia.notification.application.usecase.DeleteMemberDeviceTokensUseCase;
import com.symphonia.notification.application.usecase.RegisterDeviceTokenUseCase;
import com.symphonia.notification.domain.policy.DeviceTokenPolicy;
import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;

@CommandService
@RequiredArgsConstructor
public class DeviceTokenCommandService
        implements RegisterDeviceTokenUseCase,
                DeleteDeviceTokenUseCase,
                DeleteMemberDeviceTokensUseCase {
    private final DeviceTokenRepository deviceTokenRepository;
    private final Clock clock;

    @Override
    public void register(RegisterDeviceTokenCommand command) {
        deviceTokenRepository.save(
                command.deviceToken(), command.memberId(), LocalDateTime.now(clock));

        deviceTokenRepository.deleteAllExceptRecent(
                command.memberId(), DeviceTokenPolicy.MAX_TOKENS_PER_MEMBER);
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
