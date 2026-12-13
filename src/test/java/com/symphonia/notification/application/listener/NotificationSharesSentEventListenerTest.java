package com.symphonia.notification.application.listener;

import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.gathering.application.event.SharesSentEvent;
import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.usecase.SendNotificationUseCase;
import com.symphonia.notification.domain.vo.NotificationType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("NotificationSharesSentEventListener 단위 테스트")
class NotificationSharesSentEventListenerTest extends UnitTest {

    @InjectMocks private NotificationSharesSentEventListener listener;

    @Mock private SendNotificationUseCase sendNotificationUseCase;

    @Nested
    @DisplayName("handle 메서드는")
    class Handle {

        @Test
        @DisplayName("보냄 이벤트를 받으면 모임장에게 모임 이름을 담은 송금 알림을 보낸다")
        void shouldSendSharesSentNotificationToHost() {
            // given
            SharesSentEvent event = new SharesSentEvent(10L, "금요일 저녁", 1L, true);

            // when
            listener.handle(event);

            // then
            then(sendNotificationUseCase)
                    .should()
                    .send(
                            new SendNotificationCommand(
                                    1L, NotificationType.SHARES_SENT, 10L, "금요일 저녁", false, false));
        }
    }
}
