package com.symphonia.notification.application.listener;

import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.gathering.application.event.GatheringPurgedEvent;
import com.symphonia.notification.application.usecase.DeleteClosingRemindersUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("NotificationGatheringPurgedEventListener 단위 테스트")
class NotificationGatheringPurgedEventListenerTest extends UnitTest {

    @InjectMocks private NotificationGatheringPurgedEventListener listener;

    @Mock private DeleteClosingRemindersUseCase deleteClosingRemindersUseCase;

    @Nested
    @DisplayName("handle 메서드는")
    class Handle {

        @Test
        @DisplayName("모임 파기 이벤트를 받으면 그 모임의 발송 기록을 지운다")
        void shouldDeleteRemindersWhenGatheringPurged() {
            // when
            listener.handle(new GatheringPurgedEvent(10L));

            // then
            then(deleteClosingRemindersUseCase).should().deleteAllOfGathering(10L);
        }
    }
}
