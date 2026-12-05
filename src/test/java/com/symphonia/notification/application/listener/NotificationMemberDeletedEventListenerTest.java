package com.symphonia.notification.application.listener;

import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.member.application.event.MemberDeletedEvent;
import com.symphonia.notification.application.usecase.DeleteMemberDeviceTokensUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("NotificationMemberDeletedEventListener 단위 테스트")
class NotificationMemberDeletedEventListenerTest extends UnitTest {

    private static final Long MEMBER_ID = 1L;
    private static final String ACCESS_TOKEN = "access-token";
    private static final String IP = "127.0.0.1";

    @InjectMocks private NotificationMemberDeletedEventListener listener;

    @Mock private DeleteMemberDeviceTokensUseCase deleteMemberDeviceTokensUseCase;

    @Nested
    @DisplayName("handle 메서드는")
    class Handle {

        @Test
        @DisplayName("멤버 삭제 이벤트를 받으면 탈퇴한 회원의 기기 토큰을 지운다")
        void shouldDeleteDeviceTokensWhenMemberDeletedEventReceived() {
            // given
            MemberDeletedEvent event = MemberDeletedEvent.of(MEMBER_ID, ACCESS_TOKEN, IP);

            // when
            listener.handle(event);

            // then
            then(deleteMemberDeviceTokensUseCase).should().deleteAllOfMember(MEMBER_ID);
        }
    }
}
