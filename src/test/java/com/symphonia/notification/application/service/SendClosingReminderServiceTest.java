package com.symphonia.notification.application.service;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.symphonia.UnitTest;
import com.symphonia.notification.application.dto.command.ClosingReminderCommand;
import com.symphonia.notification.application.dto.command.SendClosingReminderCommand;
import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.dto.result.SendNotificationResult;
import com.symphonia.notification.application.usecase.ClaimClosingReminderUseCase;
import com.symphonia.notification.application.usecase.CompleteClosingReminderUseCase;
import com.symphonia.notification.application.usecase.ReleaseClosingReminderUseCase;
import com.symphonia.notification.application.usecase.SendNotificationUseCase;
import com.symphonia.notification.domain.vo.NotificationType;
import com.symphonia.notification.domain.vo.PushResult;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("SendClosingReminderService 단위 테스트")
class SendClosingReminderServiceTest extends UnitTest {

    private static final SendClosingReminderCommand COMMAND =
            new SendClosingReminderCommand(
                    1L,
                    10L,
                    "모임",
                    LocalDateTime.of(2026, 12, 6, 12, 0),
                    true,
                    true,
                    NotificationType.RECORDING_CLOSES_IN_12_HOURS);
    private static final ClosingReminderCommand REMINDER = ClosingReminderCommand.from(COMMAND);

    @InjectMocks private SendClosingReminderService service;

    @Mock private ClaimClosingReminderUseCase claimClosingReminderUseCase;
    @Mock private CompleteClosingReminderUseCase completeClosingReminderUseCase;
    @Mock private ReleaseClosingReminderUseCase releaseClosingReminderUseCase;
    @Mock private SendNotificationUseCase sendNotificationUseCase;

    @Nested
    @DisplayName("send 메서드는")
    class Send {

        @Test
        @DisplayName("선점하지 못하면 보내지 않는다")
        void shouldNotSendWhenClaimFails() {
            // given
            given(claimClosingReminderUseCase.claim(REMINDER)).willReturn(false);

            // when
            service.send(COMMAND);

            // then
            then(sendNotificationUseCase).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("모임의 연장 여부와 정산 건 존재 여부를 담아 모임장에게 보낸다")
        void shouldSendWithGatheringStateToHost() {
            // given
            givenSendResult(PushResult.DELIVERED);

            // when
            service.send(COMMAND);

            // then
            then(sendNotificationUseCase)
                    .should()
                    .send(
                            new SendNotificationCommand(
                                    1L,
                                    NotificationType.RECORDING_CLOSES_IN_12_HOURS,
                                    10L,
                                    "모임",
                                    true,
                                    true));
        }

        @Test
        @DisplayName("발송에 성공하면 완료로 남긴다")
        void shouldCompleteWhenDelivered() {
            // given
            givenSendResult(PushResult.DELIVERED);

            // when
            service.send(COMMAND);

            // then
            then(completeClosingReminderUseCase).should().complete(REMINDER);
            then(releaseClosingReminderUseCase).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("확실히 실패하면 선점을 푼다")
        void shouldReleaseWhenFailed() {
            // given
            givenSendResult(PushResult.FAILED);

            // when
            service.send(COMMAND);

            // then
            then(releaseClosingReminderUseCase).should().release(REMINDER);
            then(completeClosingReminderUseCase).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("결과를 알 수 없으면 선점을 남겨 다시 보내지 않는다")
        void shouldKeepClaimWhenUnknown() {
            // given
            givenSendResult(PushResult.UNKNOWN);

            // when
            service.send(COMMAND);

            // then
            then(releaseClosingReminderUseCase).should(never()).release(REMINDER);
            then(completeClosingReminderUseCase).shouldHaveNoInteractions();
        }
    }

    private void givenSendResult(PushResult pushResult) {
        given(claimClosingReminderUseCase.claim(REMINDER)).willReturn(true);
        given(sendNotificationUseCase.send(SendNotificationCommand.closingReminder(COMMAND)))
                .willReturn(SendNotificationResult.of(pushResult));
    }
}
