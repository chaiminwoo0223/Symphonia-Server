package com.symphonia.notification.application.listener;

import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.auth.application.event.DeviceLoggedOutEvent;
import com.symphonia.notification.application.usecase.DeleteDeviceTokenUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("NotificationDeviceLoggedOutEventListener 단위 테스트")
class NotificationDeviceLoggedOutEventListenerTest extends UnitTest {

    private static final String DEVICE_TOKEN = "device-token";

    @InjectMocks private NotificationDeviceLoggedOutEventListener listener;

    @Mock private DeleteDeviceTokenUseCase deleteDeviceTokenUseCase;

    @Nested
    @DisplayName("handle 메서드는")
    class Handle {

        @Test
        @DisplayName("기기 로그아웃 이벤트를 받으면 그 기기의 토큰을 지운다")
        void shouldDeleteDeviceTokenWhenDeviceLoggedOutEventReceived() {
            // given
            DeviceLoggedOutEvent event = new DeviceLoggedOutEvent(DEVICE_TOKEN);

            // when
            listener.handle(event);

            // then
            then(deleteDeviceTokenUseCase).should().delete(DEVICE_TOKEN);
        }
    }
}
