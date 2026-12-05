package com.symphonia.notification.infrastructure.jpa;

import com.symphonia.notification.domain.repository.ClosingReminderRepository;
import com.symphonia.notification.domain.vo.ClosingReminderKey;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ClosingReminderRepositoryImpl implements ClosingReminderRepository {
    private final ClosingReminderJpaRepository closingReminderJpaRepository;

    @Override
    public boolean claimIfAbsent(ClosingReminderKey key, LocalDateTime claimedAt) {
        return closingReminderJpaRepository.insertIfAbsent(
                        key.gatheringId(), key.recordingClosesAt(), key.type().name(), claimedAt)
                == 1;
    }

    @Override
    public void markSent(ClosingReminderKey key, LocalDateTime sentAt) {
        closingReminderJpaRepository.updateSentAt(ClosingReminderJpaEntity.Key.from(key), sentAt);
    }

    @Override
    public void release(ClosingReminderKey key) {
        closingReminderJpaRepository.deleteByKey(ClosingReminderJpaEntity.Key.from(key));
    }

    @Override
    public Set<ClosingReminderKey> findAllByGatheringIds(List<Long> gatheringIds) {
        return closingReminderJpaRepository.findAllByGatheringIds(gatheringIds).stream()
                .map(ClosingReminderJpaEntity::toDomain)
                .collect(Collectors.toSet());
    }

    @Override
    public void deleteAllByGatheringId(Long gatheringId) {
        closingReminderJpaRepository.deleteAllByGatheringId(gatheringId);
    }
}
