package com.symphonia.notification.application.service;

import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.usecase.DeleteDeviceTokenUseCase;
import com.symphonia.notification.application.usecase.GetDeviceTokensUseCase;
import com.symphonia.notification.application.usecase.SendNotificationUseCase;
import com.symphonia.notification.domain.client.PushClient;
import com.symphonia.notification.domain.vo.PushMessage;
import com.symphonia.notification.domain.vo.PushResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 회원의 모든 기기에 보낸다. 발송하는 동안 DB 커넥션을 쥐지 않도록 트랜잭션을 열지 않는다.
// FCM이 만료됐다고 알린 토큰은 다시 보내지 않도록 지운다.
@Service
@RequiredArgsConstructor
public class SendNotificationService implements SendNotificationUseCase {
    private final GetDeviceTokensUseCase getDeviceTokensUseCase;
    private final DeleteDeviceTokenUseCase deleteDeviceTokenUseCase;
    private final PushClient pushClient;

    @Override
    public void send(SendNotificationCommand command) {
        PushMessage message =
                new PushMessage(command.type(), command.gatheringId(), command.gatheringName());

        getDeviceTokensUseCase.getByMemberId(command.memberId()).deviceTokens().stream()
                .filter(
                        deviceToken ->
                                pushClient.send(deviceToken, message) == PushResult.TOKEN_EXPIRED)
                .forEach(deleteDeviceTokenUseCase::delete);
    }
}
