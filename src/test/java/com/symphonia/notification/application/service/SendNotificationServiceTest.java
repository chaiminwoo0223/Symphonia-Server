package com.symphonia.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.symphonia.UnitTest;
import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.dto.result.DeviceTokensResult;
import com.symphonia.notification.application.dto.result.SendNotificationResult;
import com.symphonia.notification.application.recorder.NotificationMetricRecorder;
import com.symphonia.notification.application.usecase.DeleteDeviceTokenUseCase;
import com.symphonia.notification.application.usecase.GetDeviceTokensUseCase;
import com.symphonia.notification.domain.client.PushClient;
import com.symphonia.notification.domain.vo.NotificationType;
import com.symphonia.notification.domain.vo.PushMessage;
import com.symphonia.notification.domain.vo.PushResult;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("SendNotificationService 단위 테스트")
class SendNotificationServiceTest extends UnitTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long GATHERING_ID = 10L;
    private static final String GATHERING_NAME = "금요일 저녁";
    private static final SendNotificationCommand COMMAND =
            new SendNotificationCommand(
                    MEMBER_ID,
                    NotificationType.SHARES_SENT,
                    GATHERING_ID,
                    GATHERING_NAME,
                    false,
                    false);
    private static final PushMessage MESSAGE =
            new PushMessage(
                    NotificationType.SHARES_SENT, GATHERING_ID, GATHERING_NAME, false, false);

    @InjectMocks private SendNotificationService sendNotificationService;

    @Mock private GetDeviceTokensUseCase getDeviceTokensUseCase;
    @Mock private DeleteDeviceTokenUseCase deleteDeviceTokenUseCase;
    @Mock private PushClient pushClient;
    @Mock private NotificationMetricRecorder notificationMetricRecorder;

    @Nested
    @DisplayName("send 메서드는")
    class Send {

        @Test
        @DisplayName("모든 기기에 보내고 만료됐다고 응답한 토큰만 지운다")
        void shouldSendToEveryDeviceAndDeleteExpiredToken() {
            // given
            given(getDeviceTokensUseCase.getByMemberId(MEMBER_ID))
                    .willReturn(DeviceTokensResult.of(List.of("expired", "failed", "alive")));
            given(pushClient.send("expired", MESSAGE)).willReturn(PushResult.TOKEN_EXPIRED);
            given(pushClient.send("failed", MESSAGE)).willReturn(PushResult.FAILED);
            given(pushClient.send("alive", MESSAGE)).willReturn(PushResult.DELIVERED);

            // when
            SendNotificationResult result = sendNotificationService.send(COMMAND);

            // then
            assertThat(result.pushResult()).isEqualTo(PushResult.DELIVERED);
            then(pushClient).should().send("alive", MESSAGE);
            then(notificationMetricRecorder).should().recordSent(NotificationType.SHARES_SENT);
            then(notificationMetricRecorder)
                    .should()
                    .recordPushed(NotificationType.SHARES_SENT, PushResult.TOKEN_EXPIRED);
            then(notificationMetricRecorder)
                    .should()
                    .recordPushed(NotificationType.SHARES_SENT, PushResult.FAILED);
            then(notificationMetricRecorder)
                    .should()
                    .recordPushed(NotificationType.SHARES_SENT, PushResult.DELIVERED);
            then(deleteDeviceTokenUseCase).should().delete("expired");
            then(deleteDeviceTokenUseCase).shouldHaveNoMoreInteractions();
        }

        @Test
        @DisplayName("성공한 기기가 없고 결과를 알 수 없는 기기가 있으면 알 수 없음을 반환한다")
        void shouldReturnUnknownWhenNoneDeliveredAndAnyUnknown() {
            // given
            given(getDeviceTokensUseCase.getByMemberId(MEMBER_ID))
                    .willReturn(DeviceTokensResult.of(List.of("failed", "unknown")));
            given(pushClient.send("failed", MESSAGE)).willReturn(PushResult.FAILED);
            given(pushClient.send("unknown", MESSAGE)).willReturn(PushResult.UNKNOWN);

            // when
            SendNotificationResult result = sendNotificationService.send(COMMAND);

            // then
            assertThat(result.pushResult()).isEqualTo(PushResult.UNKNOWN);
            then(notificationMetricRecorder).should(never()).recordSent(any());
            then(notificationMetricRecorder)
                    .should()
                    .recordPushed(NotificationType.SHARES_SENT, PushResult.UNKNOWN);
        }

        @Test
        @DisplayName("등록한 기기가 없으면 보내지 않고 실패를 반환한다")
        void shouldReturnFailedWhenNoDevice() {
            // given
            given(getDeviceTokensUseCase.getByMemberId(MEMBER_ID))
                    .willReturn(DeviceTokensResult.of(List.of()));

            // when
            SendNotificationResult result = sendNotificationService.send(COMMAND);

            // then
            assertThat(result.pushResult()).isEqualTo(PushResult.FAILED);
            then(pushClient).shouldHaveNoInteractions();
            then(notificationMetricRecorder).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("모든 기기의 발송이 실패하면 실패를 반환하고 보낸 알림으로 세지 않는다")
        void shouldReturnFailedWhenEveryDeviceFails() {
            // given
            given(getDeviceTokensUseCase.getByMemberId(MEMBER_ID))
                    .willReturn(DeviceTokensResult.of(List.of("expired", "failed")));
            given(pushClient.send("expired", MESSAGE)).willReturn(PushResult.TOKEN_EXPIRED);
            given(pushClient.send("failed", MESSAGE)).willReturn(PushResult.FAILED);

            // when
            SendNotificationResult result = sendNotificationService.send(COMMAND);

            // then
            assertThat(result.pushResult()).isEqualTo(PushResult.FAILED);
            then(notificationMetricRecorder).should(never()).recordSent(any());
        }
    }
}
