package com.symphonia.notification.application.service;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.dto.result.DeviceTokensResult;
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
                    MEMBER_ID, NotificationType.SHARES_SENT, GATHERING_ID, GATHERING_NAME);
    private static final PushMessage MESSAGE =
            new PushMessage(NotificationType.SHARES_SENT, GATHERING_ID, GATHERING_NAME);

    @InjectMocks private SendNotificationService sendNotificationService;

    @Mock private GetDeviceTokensUseCase getDeviceTokensUseCase;
    @Mock private DeleteDeviceTokenUseCase deleteDeviceTokenUseCase;
    @Mock private PushClient pushClient;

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
            sendNotificationService.send(COMMAND);

            // then
            then(pushClient).should().send("alive", MESSAGE);
            then(deleteDeviceTokenUseCase).should().delete("expired");
            then(deleteDeviceTokenUseCase).shouldHaveNoMoreInteractions();
        }
    }
}
