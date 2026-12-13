package com.symphonia.notification.application.service;

import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.dto.result.SendNotificationResult;
import com.symphonia.notification.application.recorder.NotificationMetricRecorder;
import com.symphonia.notification.application.usecase.DeleteDeviceTokenUseCase;
import com.symphonia.notification.application.usecase.GetDeviceTokensUseCase;
import com.symphonia.notification.application.usecase.SendNotificationUseCase;
import com.symphonia.notification.domain.client.PushClient;
import com.symphonia.notification.domain.vo.PushMessage;
import com.symphonia.notification.domain.vo.PushResult;
import java.util.List;
import java.util.Optional;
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
    private final NotificationMetricRecorder notificationMetricRecorder;

    @Override
    public SendNotificationResult send(SendNotificationCommand command) {
        PushMessage message =
                new PushMessage(
                        command.type(),
                        command.gatheringId(),
                        command.gatheringName(),
                        command.recordingExtended(),
                        command.settlementRecorded());

        List<PushResult> results =
                getDeviceTokensUseCase.getByMemberId(command.memberId()).deviceTokens().stream()
                        .map(deviceToken -> sendTo(deviceToken, message))
                        .toList();

        PushResult result = PushResult.combine(results);
        Optional.of(command.type())
                .filter(_ -> result == PushResult.DELIVERED)
                .ifPresent(notificationMetricRecorder::recordSent);

        return SendNotificationResult.of(result);
    }

    private PushResult sendTo(String deviceToken, PushMessage message) {
        PushResult result = pushClient.send(deviceToken, message);
        notificationMetricRecorder.recordPushed(message.type(), result);
        Optional.of(deviceToken)
                .filter(_ -> result == PushResult.TOKEN_EXPIRED)
                .ifPresent(deleteDeviceTokenUseCase::delete);

        return result;
    }
}
