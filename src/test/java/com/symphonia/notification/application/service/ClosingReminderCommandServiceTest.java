package com.symphonia.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.global.config.TimeConfig;
import com.symphonia.notification.application.dto.command.ClosingReminderCommand;
import com.symphonia.notification.domain.repository.ClosingReminderRepository;
import com.symphonia.notification.domain.vo.ClosingReminderKey;
import com.symphonia.notification.domain.vo.NotificationType;
import java.time.Clock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

@DisplayName("ClosingReminderCommandService 단위 테스트")
class ClosingReminderCommandServiceTest extends UnitTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 5, 12, 0);
    private static final ClosingReminderCommand COMMAND =
            new ClosingReminderCommand(
                    10L, NOW.plusHours(20), NotificationType.RECORDING_CLOSES_IN_24_HOURS);
    private static final ClosingReminderKey KEY =
            new ClosingReminderKey(
                    10L, NOW.plusHours(20), NotificationType.RECORDING_CLOSES_IN_24_HOURS);

    private ClosingReminderCommandService service;

    @Mock private ClosingReminderRepository closingReminderRepository;

    @BeforeEach
    void setUp() {
        service =
                new ClosingReminderCommandService(
                        closingReminderRepository,
                        Clock.fixed(
                                NOW.atZone(TimeConfig.SERVICE_ZONE).toInstant(),
                                TimeConfig.SERVICE_ZONE));
    }

    @Nested
    @DisplayName("claim 메서드는")
    class Claim {

        @Test
        @DisplayName("지금 시각으로 선점한 결과를 반환한다")
        void shouldReturnClaimResult() {
            // given
            given(closingReminderRepository.claimIfAbsent(KEY, NOW)).willReturn(true);

            // when
            boolean claimed = service.claim(COMMAND);

            // then
            assertThat(claimed).isTrue();
        }
    }

    @Nested
    @DisplayName("complete 메서드는")
    class Complete {

        @Test
        @DisplayName("지금 시각을 발송 시각으로 남긴다")
        void shouldMarkSentWithNow() {
            // when
            service.complete(COMMAND);

            // then
            then(closingReminderRepository).should().markSent(KEY, NOW);
        }
    }

    @Nested
    @DisplayName("release 메서드는")
    class Release {

        @Test
        @DisplayName("선점을 푼다")
        void shouldReleaseClaim() {
            // when
            service.release(COMMAND);

            // then
            then(closingReminderRepository).should().release(KEY);
        }
    }

    @Nested
    @DisplayName("deleteAllOfGathering 메서드는")
    class DeleteAllOfGathering {

        @Test
        @DisplayName("모임의 발송 기록을 지운다")
        void shouldDeleteRemindersOfGathering() {
            // when
            service.deleteAllOfGathering(10L);

            // then
            then(closingReminderRepository).should().deleteAllByGatheringId(10L);
        }
    }
}
