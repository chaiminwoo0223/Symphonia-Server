package com.symphonia.notification.application.service;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

import com.symphonia.UnitTest;
import com.symphonia.global.config.TimeConfig;
import com.symphonia.notification.application.dto.command.RegisterDeviceTokenCommand;
import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mock;

@DisplayName("DeviceTokenCommandService 단위 테스트")
class DeviceTokenCommandServiceTest extends UnitTest {

    private static final Long MEMBER_ID = 1L;
    private static final String DEVICE_TOKEN = "device-token";

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 6, 12, 0);

    private DeviceTokenCommandService deviceTokenCommandService;

    @Mock private DeviceTokenRepository deviceTokenRepository;

    @BeforeEach
    void setUp() {
        Clock clock =
                Clock.fixed(
                        NOW.atZone(TimeConfig.SERVICE_ZONE).toInstant(), TimeConfig.SERVICE_ZONE);
        deviceTokenCommandService = new DeviceTokenCommandService(deviceTokenRepository, clock);
    }

    @Nested
    @DisplayName("register 메서드는")
    class Register {

        @Test
        @DisplayName("기기 토큰을 저장하고 회원당 10개를 넘는 오래된 토큰을 지운다")
        void shouldSaveAndTrimDeviceTokensWhenRegistered() {
            // when
            deviceTokenCommandService.register(
                    RegisterDeviceTokenCommand.of(MEMBER_ID, DEVICE_TOKEN));

            // then
            InOrder inOrder = inOrder(deviceTokenRepository);
            inOrder.verify(deviceTokenRepository).save(DEVICE_TOKEN, MEMBER_ID, NOW);
            inOrder.verify(deviceTokenRepository).deleteAllExceptRecent(MEMBER_ID, 10);
        }
    }

    @Nested
    @DisplayName("delete 메서드는")
    class Delete {

        @Test
        @DisplayName("기기 토큰 하나를 지운다")
        void shouldDeleteDeviceTokenWhenRequested() {
            // when
            deviceTokenCommandService.delete(DEVICE_TOKEN);

            // then
            verify(deviceTokenRepository).delete(DEVICE_TOKEN);
        }
    }

    @Nested
    @DisplayName("deleteAllOfMember 메서드는")
    class DeleteAllOfMember {

        @Test
        @DisplayName("회원의 기기 토큰을 모두 지운다")
        void shouldDeleteDeviceTokensWhenRequestedByMember() {
            // when
            deviceTokenCommandService.deleteAllOfMember(MEMBER_ID);

            // then
            verify(deviceTokenRepository).deleteAllByMemberId(MEMBER_ID);
        }
    }
}
