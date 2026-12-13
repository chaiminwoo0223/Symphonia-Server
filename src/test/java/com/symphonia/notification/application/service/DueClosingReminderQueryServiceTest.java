package com.symphonia.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;

import com.symphonia.UnitTest;
import com.symphonia.gathering.application.dto.result.ClosingGatheringsResult;
import com.symphonia.gathering.application.usecase.GetClosingGatheringsUseCase;
import com.symphonia.global.config.TimeConfig;
import com.symphonia.notification.application.dto.result.ClosingRemindersResult;
import com.symphonia.notification.domain.repository.ClosingReminderRepository;
import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import com.symphonia.notification.domain.vo.ClosingReminderKey;
import com.symphonia.notification.domain.vo.NotificationType;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

@DisplayName("DueClosingReminderQueryService 단위 테스트")
class DueClosingReminderQueryServiceTest extends UnitTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 5, 12, 0);
    private static final Long HOST_ID = 1L;
    private static final Long UNREACHABLE_HOST_ID = 2L;

    private DueClosingReminderQueryService service;

    @Mock private GetClosingGatheringsUseCase getClosingGatheringsUseCase;
    @Mock private DeviceTokenRepository deviceTokenRepository;
    @Mock private ClosingReminderRepository closingReminderRepository;

    @BeforeEach
    void setUp() {
        service =
                new DueClosingReminderQueryService(
                        getClosingGatheringsUseCase,
                        deviceTokenRepository,
                        closingReminderRepository,
                        Clock.fixed(
                                NOW.atZone(TimeConfig.SERVICE_ZONE).toInstant(),
                                TimeConfig.SERVICE_ZONE));
    }

    @Nested
    @DisplayName("getDue 메서드는")
    class GetDue {

        @Test
        @DisplayName("마감까지 12시간 이하면 12시간 알림, 그보다 남으면 24시간 알림으로 마감이 가까운 순서로 반환한다")
        void shouldChooseTypeByRemainingTime() {
            // given
            givenGatherings(
                    gathering(10L, HOST_ID, NOW.plusHours(12).plusSeconds(1)),
                    gathering(11L, HOST_ID, NOW.plusHours(12)));
            givenReachableHost();

            // when
            ClosingRemindersResult result = service.getDue();

            // then
            assertThat(result.reminders())
                    .extracting(
                            ClosingRemindersResult.Reminder::gatheringId,
                            ClosingRemindersResult.Reminder::type)
                    .containsExactly(
                            tuple(11L, NotificationType.RECORDING_CLOSES_IN_12_HOURS),
                            tuple(10L, NotificationType.RECORDING_CLOSES_IN_24_HOURS));
        }

        @Test
        @DisplayName("기기 토큰이 없는 모임장의 모임과 이미 선점한 알림은 제외한다")
        void shouldExcludeUnreachableAndClaimed() {
            // given
            LocalDateTime closesAt = NOW.plusHours(20);
            givenGatherings(
                    gathering(10L, UNREACHABLE_HOST_ID, closesAt),
                    gathering(11L, HOST_ID, closesAt),
                    gathering(12L, HOST_ID, closesAt));
            givenReachableHost();
            given(closingReminderRepository.findAllByGatheringIds(anyList()))
                    .willReturn(
                            Set.of(
                                    new ClosingReminderKey(
                                            11L,
                                            closesAt,
                                            NotificationType.RECORDING_CLOSES_IN_24_HOURS)));

            // when
            ClosingRemindersResult result = service.getDue();

            // then
            assertThat(result.reminders())
                    .extracting(ClosingRemindersResult.Reminder::gatheringId)
                    .containsExactly(12L);
        }

        @Test
        @DisplayName("24시간 알림을 선점했어도 마감이 12시간 이하로 남으면 12시간 알림을 반환한다")
        void shouldReturnLastReminderWhenFirstReminderClaimed() {
            // given
            LocalDateTime closesAt = NOW.plusHours(12);
            givenGatherings(gathering(10L, HOST_ID, closesAt));
            givenReachableHost();
            given(closingReminderRepository.findAllByGatheringIds(anyList()))
                    .willReturn(
                            Set.of(
                                    new ClosingReminderKey(
                                            10L,
                                            closesAt,
                                            NotificationType.RECORDING_CLOSES_IN_24_HOURS)));

            // when
            ClosingRemindersResult result = service.getDue();

            // then
            assertThat(result.reminders())
                    .extracting(ClosingRemindersResult.Reminder::type)
                    .containsExactly(NotificationType.RECORDING_CLOSES_IN_12_HOURS);
        }

        @Test
        @DisplayName("연장한 모임은 연장 여부를 담아 반환한다")
        void shouldKeepRecordingExtendedWhenGatheringExtended() {
            // given
            givenGatherings(
                    new ClosingGatheringsResult.Gathering(
                            10L, HOST_ID, "모임", NOW.plusHours(20), true, false));
            givenReachableHost();

            // when
            ClosingRemindersResult result = service.getDue();

            // then
            assertThat(result.reminders())
                    .extracting(ClosingRemindersResult.Reminder::recordingExtended)
                    .containsExactly(true);
        }

        @Test
        @DisplayName("정산 건이 있는 모임은 마감이 12시간 이하로 남았을 때만 12시간 알림을 반환한다")
        void shouldReturnOnlyLastReminderWhenSettlementRecorded() {
            // given
            givenGatherings(
                    recordedGathering(10L, NOW.plusHours(12).plusSeconds(1)),
                    recordedGathering(11L, NOW.plusHours(12)));
            givenReachableHost();

            // when
            ClosingRemindersResult result = service.getDue();

            // then
            assertThat(result.reminders())
                    .extracting(
                            ClosingRemindersResult.Reminder::gatheringId,
                            ClosingRemindersResult.Reminder::type,
                            ClosingRemindersResult.Reminder::settlementRecorded)
                    .containsExactly(
                            tuple(11L, NotificationType.RECORDING_CLOSES_IN_12_HOURS, true));
        }

        @Test
        @DisplayName("보내지 않는 알림을 거른 뒤에 한 주기의 건수를 제한한다")
        void shouldLimitAfterExcludingRecordedGatherings() {
            // given
            givenGatherings(
                    LongStream.rangeClosed(1, 51)
                            .mapToObj(
                                    id ->
                                            id <= 50
                                                    ? recordedGathering(id, NOW.plusHours(13))
                                                    : gathering(id, HOST_ID, NOW.plusHours(20)))
                            .toArray(ClosingGatheringsResult.Gathering[]::new));
            givenReachableHost();

            // when
            ClosingRemindersResult result = service.getDue();

            // then
            assertThat(result.reminders())
                    .extracting(ClosingRemindersResult.Reminder::gatheringId)
                    .containsExactly(51L);
        }

        @Test
        @DisplayName("보낼 수 없는 모임을 거른 뒤에 한 주기의 건수를 50건으로 제한한다")
        void shouldLimitAfterFiltering() {
            // given
            givenGatherings(
                    LongStream.rangeClosed(1, 100)
                            .mapToObj(
                                    id ->
                                            gathering(
                                                    id,
                                                    id <= 49 ? UNREACHABLE_HOST_ID : HOST_ID,
                                                    NOW.plusHours(20)))
                            .toArray(ClosingGatheringsResult.Gathering[]::new));
            givenReachableHost();

            // when
            ClosingRemindersResult result = service.getDue();

            // then
            assertThat(result.reminders())
                    .hasSize(50)
                    .extracting(ClosingRemindersResult.Reminder::hostMemberId)
                    .containsOnly(HOST_ID);
        }
    }

    private void givenGatherings(ClosingGatheringsResult.Gathering... gatherings) {
        given(getClosingGatheringsUseCase.getClosingWithin(Duration.ofHours(24)))
                .willReturn(new ClosingGatheringsResult(List.of(gatherings)));
    }

    private void givenReachableHost() {
        given(deviceTokenRepository.findMemberIdsHavingToken(anyList()))
                .willReturn(Set.of(HOST_ID));
    }

    private ClosingGatheringsResult.Gathering gathering(
            Long gatheringId, Long hostMemberId, LocalDateTime closesAt) {
        return new ClosingGatheringsResult.Gathering(
                gatheringId, hostMemberId, "모임", closesAt, false, false);
    }

    private ClosingGatheringsResult.Gathering recordedGathering(
            Long gatheringId, LocalDateTime closesAt) {
        return new ClosingGatheringsResult.Gathering(
                gatheringId, HOST_ID, "모임", closesAt, false, true);
    }
}
