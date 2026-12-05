package com.symphonia.notification.infrastructure.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import com.symphonia.RepositoryTest;
import com.symphonia.notification.domain.vo.ClosingReminderKey;
import com.symphonia.notification.domain.vo.NotificationType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@DisplayName("ClosingReminderRepositoryImpl 테스트")
@Import(ClosingReminderRepositoryImpl.class)
class ClosingReminderRepositoryImplTest extends RepositoryTest {

    private static final LocalDateTime CLOSES_AT = LocalDateTime.of(2026, 12, 6, 12, 0);
    private static final LocalDateTime CLAIMED_AT = CLOSES_AT.minusHours(24);
    private static final ClosingReminderKey KEY =
            new ClosingReminderKey(10L, CLOSES_AT, NotificationType.RECORDING_CLOSES_IN_24_HOURS);

    @Autowired private ClosingReminderRepositoryImpl closingReminderRepository;
    @Autowired private ClosingReminderJpaRepository closingReminderJpaRepository;

    @Nested
    @DisplayName("claimIfAbsent 메서드는")
    class ClaimIfAbsent {

        @Test
        @DisplayName("이미 선점한 알림이면 false를 반환한다")
        void shouldReturnFalseWhenAlreadyClaimed() {
            // given
            closingReminderRepository.claimIfAbsent(KEY, CLAIMED_AT);

            // when
            boolean claimed = closingReminderRepository.claimIfAbsent(KEY, CLAIMED_AT);

            // then
            assertThat(claimed).isFalse();
        }

        @Test
        @DisplayName("연장으로 마감 시각이 바뀌면 다시 선점한다")
        void shouldClaimAgainWhenClosingTimeChanged() {
            // given
            closingReminderRepository.claimIfAbsent(KEY, CLAIMED_AT);
            ClosingReminderKey extended =
                    new ClosingReminderKey(KEY.gatheringId(), CLOSES_AT.plusHours(48), KEY.type());

            // when
            boolean claimed = closingReminderRepository.claimIfAbsent(extended, CLAIMED_AT);

            // then
            assertThat(claimed).isTrue();
        }
    }

    @Nested
    @DisplayName("markSent 메서드는")
    class MarkSent {

        @Test
        @DisplayName("발송 시각을 남긴다")
        void shouldRecordSentAt() {
            // given
            closingReminderRepository.claimIfAbsent(KEY, CLAIMED_AT);

            // when
            closingReminderRepository.markSent(KEY, CLAIMED_AT.plusSeconds(1));

            // then
            assertThat(closingReminderJpaRepository.findAll())
                    .extracting(ClosingReminderJpaEntity::getSentAt)
                    .containsExactly(CLAIMED_AT.plusSeconds(1));
        }
    }

    @Nested
    @DisplayName("release 메서드는")
    class Release {

        @Test
        @DisplayName("선점한 행을 지운다")
        void shouldDeleteClaimedRow() {
            // given
            closingReminderRepository.claimIfAbsent(KEY, CLAIMED_AT);

            // when
            closingReminderRepository.release(KEY);

            // then
            assertThat(closingReminderJpaRepository.findAll()).isEmpty();
        }
    }

    @Nested
    @DisplayName("findAllByGatheringIds 메서드는")
    class FindAllByGatheringIds {

        @Test
        @DisplayName("모임이 없으면 빈 집합을 반환한다")
        void shouldReturnEmptyWhenNoGatheringIds() {
            // when
            Set<ClosingReminderKey> result =
                    closingReminderRepository.findAllByGatheringIds(List.of());

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("deleteAllByGatheringId 메서드는")
    class DeleteAllByGatheringId {

        @Test
        @DisplayName("그 모임의 기록만 지운다")
        void shouldDeleteOnlyRemindersOfGathering() {
            // given
            ClosingReminderKey other = new ClosingReminderKey(11L, CLOSES_AT, KEY.type());
            closingReminderRepository.claimIfAbsent(KEY, CLAIMED_AT);
            closingReminderRepository.claimIfAbsent(other, CLAIMED_AT);

            // when
            closingReminderRepository.deleteAllByGatheringId(KEY.gatheringId());

            // then
            assertThat(closingReminderRepository.findAllByGatheringIds(List.of(10L, 11L)))
                    .containsExactly(other);
        }
    }
}
