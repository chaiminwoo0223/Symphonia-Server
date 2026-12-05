package com.symphonia.notification.application.listener;

import static org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT;

import com.symphonia.gathering.application.event.SharesSentEvent;
import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.usecase.SendNotificationUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

// 모임장이 결제자인 "보냈어요"만 알린다. 발송이 느리거나 실패해도 "보냈어요" 요청에 영향이 없도록 커밋 뒤에 별도 스레드에서 보낸다.
// 조건은 스레드 풀에 넘기기 전에 판단하므로, 알리지 않는 이벤트는 대기열을 차지하지 않는다.
@Component
@RequiredArgsConstructor
public class NotificationSharesSentEventListener {
    private final SendNotificationUseCase sendNotificationUseCase;

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = AFTER_COMMIT, condition = "#event.paidToHost()")
    public void handle(SharesSentEvent event) {
        sendNotificationUseCase.send(SendNotificationCommand.sharesSent(event));
    }
}
