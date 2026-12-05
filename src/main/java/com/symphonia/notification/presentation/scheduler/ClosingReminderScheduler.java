package com.symphonia.notification.presentation.scheduler;

import com.symphonia.notification.application.dto.command.SendClosingReminderCommand;
import com.symphonia.notification.application.dto.result.ClosingRemindersResult;
import com.symphonia.notification.application.usecase.GetDueClosingRemindersUseCase;
import com.symphonia.notification.application.usecase.SendClosingReminderUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 기록 마감이 가까운 모임의 모임장에게 알린다. 대상은 매번 조건으로 다시 찾으므로, 한 주기를 놓쳐도 다음 주기에 보낸다.
// 종료하느라 인터럽트되면 남은 알림은 선점하지 않고 멈춘다. 선점하면 보내지 못한 알림을 다시 보내지 않기 때문이다.
// 테스트는 UseCase를 직접 부르므로 테스트 프로파일에서는 띄우지 않는다.
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "notification.closing-reminder.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class ClosingReminderScheduler {
    private final GetDueClosingRemindersUseCase getDueClosingRemindersUseCase;
    private final SendClosingReminderUseCase sendClosingReminderUseCase;

    @Scheduled(fixedDelayString = "${notification.closing-reminder.interval}")
    public void sendClosingReminders() {
        getDueClosingRemindersUseCase.getDue().reminders().stream()
                .takeWhile(_ -> !Thread.currentThread().isInterrupted())
                .forEach(this::send);
    }

    // 한 모임의 실패가 다른 모임의 알림을 막지 않게 한다. 로그에는 모임 id만 남긴다.
    private void send(ClosingRemindersResult.Reminder reminder) {
        try {
            sendClosingReminderUseCase.send(SendClosingReminderCommand.from(reminder));
        } catch (RuntimeException e) {
            log.error("[Notification] gatheringId={} 마감 임박 알림 발송 실패", reminder.gatheringId(), e);
        }
    }
}
