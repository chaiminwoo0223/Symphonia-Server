package com.symphonia.notification.infrastructure.jpa;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClosingReminderJpaRepository
        extends JpaRepository<ClosingReminderJpaEntity, ClosingReminderJpaEntity.Key> {
    // 같은 알림을 동시에 선점해도 한 행만 생긴다. 늦은 쪽은 먼저 넣은 트랜잭션이 끝난 뒤 0을 받는다.
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO closing_reminder (gathering_id, recording_closes_at, type, claimed_at)
                    VALUES (:gatheringId, :recordingClosesAt, :type, :claimedAt)
                    ON CONFLICT (gathering_id, recording_closes_at, type) DO NOTHING
                    """,
            nativeQuery = true)
    int insertIfAbsent(
            @Param("gatheringId") Long gatheringId,
            @Param("recordingClosesAt") LocalDateTime recordingClosesAt,
            @Param("type") String type,
            @Param("claimedAt") LocalDateTime claimedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            "UPDATE ClosingReminderJpaEntity reminder SET reminder.sentAt = :sentAt"
                    + " WHERE reminder.key = :key")
    void updateSentAt(
            @Param("key") ClosingReminderJpaEntity.Key key, @Param("sentAt") LocalDateTime sentAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM ClosingReminderJpaEntity reminder WHERE reminder.key = :key")
    void deleteByKey(@Param("key") ClosingReminderJpaEntity.Key key);

    @Query(
            "SELECT reminder FROM ClosingReminderJpaEntity reminder"
                    + " WHERE reminder.key.gatheringId IN :gatheringIds")
    List<ClosingReminderJpaEntity> findAllByGatheringIds(
            @Param("gatheringIds") List<Long> gatheringIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            "DELETE FROM ClosingReminderJpaEntity reminder"
                    + " WHERE reminder.key.gatheringId = :gatheringId")
    void deleteAllByGatheringId(@Param("gatheringId") Long gatheringId);
}
