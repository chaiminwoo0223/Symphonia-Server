package com.symphonia.notification.application.listener;

import static org.assertj.core.api.Assertions.assertThat;

import com.symphonia.IntegrationTest;
import com.symphonia.gathering.application.event.GatheringPurgedEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

class NotificationGatheringPurgedIntegrationTest extends IntegrationTest {

    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    void deleteReminders() {
        jdbcTemplate.update("DELETE FROM closing_reminder");
    }

    @Nested
    @DisplayName("handle 메서드는 모임 파기 이벤트가 커밋되면")
    class Handle {

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        @DisplayName("그 모임의 발송 기록이 지워진다")
        void shouldDeleteReminders() {
            // given
            jdbcTemplate.update(
                    """
                    INSERT INTO closing_reminder
                        (gathering_id, recording_closes_at, type, claimed_at)
                    VALUES (10, now(), 'RECORDING_CLOSES_IN_24_HOURS', now())
                    """);

            // when
            transactionTemplate.executeWithoutResult(
                    _ -> eventPublisher.publishEvent(new GatheringPurgedEvent(10L)));

            // then
            assertThat(
                            jdbcTemplate.queryForObject(
                                    "SELECT COUNT(*) FROM closing_reminder", Long.class))
                    .isZero();
        }
    }
}
