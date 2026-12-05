package com.symphonia.notification.domain.repository;

import com.symphonia.notification.domain.vo.ClosingReminderKey;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public interface ClosingReminderRepository {
    // 아직 선점하지 않은 알림이면 선점하고 true를 돌려준다. 동시에 불러도 한 쪽만 true다.
    boolean claimIfAbsent(ClosingReminderKey key, LocalDateTime claimedAt);

    void markSent(ClosingReminderKey key, LocalDateTime sentAt);

    // 선점을 풀어 다시 보낼 수 있게 한다.
    void release(ClosingReminderKey key);

    // 모임들의 선점했거나 보낸 알림을 돌려준다.
    Set<ClosingReminderKey> findAllByGatheringIds(List<Long> gatheringIds);

    void deleteAllByGatheringId(Long gatheringId);
}
