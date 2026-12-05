package com.symphonia.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.symphonia.UnitTest;
import com.symphonia.notification.application.dto.result.DeviceTokensResult;
import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("DeviceTokenQueryService 단위 테스트")
class DeviceTokenQueryServiceTest extends UnitTest {

    private static final Long MEMBER_ID = 1L;

    @InjectMocks private DeviceTokenQueryService deviceTokenQueryService;

    @Mock private DeviceTokenRepository deviceTokenRepository;

    @Nested
    @DisplayName("getByMemberId 메서드는")
    class GetByMemberId {

        @Test
        @DisplayName("회원의 기기 토큰을 반환한다")
        void shouldReturnDeviceTokensOfMember() {
            // given
            given(deviceTokenRepository.findAllByMemberId(MEMBER_ID))
                    .willReturn(List.of("first", "second"));

            // when
            DeviceTokensResult result = deviceTokenQueryService.getByMemberId(MEMBER_ID);

            // then
            assertThat(result.deviceTokens()).containsExactly("first", "second");
        }
    }
}
