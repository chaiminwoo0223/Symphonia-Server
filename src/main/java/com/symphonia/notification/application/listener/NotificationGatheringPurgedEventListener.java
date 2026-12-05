package com.symphonia.notification.application.listener;

import static org.springframework.transaction.event.TransactionPhase.BEFORE_COMMIT;

import com.symphonia.gathering.application.event.GatheringPurgedEvent;
import com.symphonia.notification.application.usecase.DeleteClosingRemindersUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

// 발송 기록은 모임 삭제와 같은 DB를 바꾸므로 커밋 직전에 같은 트랜잭션에서 지운다.
@Component
@RequiredArgsConstructor
public class NotificationGatheringPurgedEventListener {
    private final DeleteClosingRemindersUseCase deleteClosingRemindersUseCase;

    @TransactionalEventListener(phase = BEFORE_COMMIT)
    public void handle(GatheringPurgedEvent event) {
        deleteClosingRemindersUseCase.deleteAllOfGathering(event.gatheringId());
    }
}
