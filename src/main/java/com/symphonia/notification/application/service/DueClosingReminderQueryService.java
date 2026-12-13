package com.symphonia.notification.application.service;

import com.symphonia.common.annotation.QueryService;
import com.symphonia.gathering.application.dto.result.ClosingGatheringsResult;
import com.symphonia.gathering.application.usecase.GetClosingGatheringsUseCase;
import com.symphonia.notification.application.dto.result.ClosingRemindersResult;
import com.symphonia.notification.application.usecase.GetDueClosingRemindersUseCase;
import com.symphonia.notification.domain.policy.ClosingReminderPolicy;
import com.symphonia.notification.domain.repository.ClosingReminderRepository;
import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import com.symphonia.notification.domain.vo.ClosingReminderKey;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;

// 보낼 수 없는 모임(기기 토큰 없음)과 보내지 않는 알림, 이미 선점한 알림을 거른 뒤에 건수를 제한한다.
// 먼저 제한하면 보낼 것이 없는 모임이 자리를 차지해 다른 모임의 알림이 밀린다. 마감이 가까운 순서로 보낸다.
@QueryService
@RequiredArgsConstructor
public class DueClosingReminderQueryService implements GetDueClosingRemindersUseCase {
    private final GetClosingGatheringsUseCase getClosingGatheringsUseCase;
    private final DeviceTokenRepository deviceTokenRepository;
    private final ClosingReminderRepository closingReminderRepository;
    private final Clock clock;

    @Override
    public ClosingRemindersResult getDue() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<ClosingGatheringsResult.Gathering> gatherings =
                getClosingGatheringsUseCase
                        .getClosingWithin(ClosingReminderPolicy.WINDOW)
                        .gatherings();
        Set<Long> reachableMemberIds =
                deviceTokenRepository.findMemberIdsHavingToken(
                        gatherings.stream()
                                .map(ClosingGatheringsResult.Gathering::hostMemberId)
                                .toList());
        Set<ClosingReminderKey> claimed =
                closingReminderRepository.findAllByGatheringIds(
                        gatherings.stream()
                                .map(ClosingGatheringsResult.Gathering::gatheringId)
                                .toList());

        return ClosingRemindersResult.of(
                gatherings.stream()
                        .filter(gathering -> reachableMemberIds.contains(gathering.hostMemberId()))
                        .sorted(
                                Comparator.comparing(
                                        ClosingGatheringsResult.Gathering::recordingClosesAt))
                        .map(gathering -> toReminder(gathering, now))
                        .filter(this::isSendable)
                        .filter(reminder -> !claimed.contains(toKey(reminder)))
                        .limit(ClosingReminderPolicy.MAX_REMINDERS_PER_CYCLE)
                        .toList());
    }

    private ClosingRemindersResult.Reminder toReminder(
            ClosingGatheringsResult.Gathering gathering, LocalDateTime now) {
        return ClosingRemindersResult.Reminder.of(
                gathering, ClosingReminderPolicy.typeOf(gathering.recordingClosesAt(), now));
    }

    private boolean isSendable(ClosingRemindersResult.Reminder reminder) {
        return ClosingReminderPolicy.isSendable(reminder.type(), reminder.settlementRecorded());
    }

    private ClosingReminderKey toKey(ClosingRemindersResult.Reminder reminder) {
        return new ClosingReminderKey(
                reminder.gatheringId(), reminder.recordingClosesAt(), reminder.type());
    }
}
