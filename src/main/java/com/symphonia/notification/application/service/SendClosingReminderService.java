package com.symphonia.notification.application.service;

import com.symphonia.notification.application.dto.command.ClosingReminderCommand;
import com.symphonia.notification.application.dto.command.SendClosingReminderCommand;
import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.usecase.ClaimClosingReminderUseCase;
import com.symphonia.notification.application.usecase.CompleteClosingReminderUseCase;
import com.symphonia.notification.application.usecase.ReleaseClosingReminderUseCase;
import com.symphonia.notification.application.usecase.SendClosingReminderUseCase;
import com.symphonia.notification.application.usecase.SendNotificationUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 보내기 전에 선점해 커밋하므로 서버가 여러 대여도 한 대만 보낸다. 선점, 완료, 해제는 각각 짧은 트랜잭션이고 발송은 트랜잭션 밖에서 한다.
// 확실히 실패하면 선점을 풀어 다음 주기에 다시 보낸다.
// 결과를 알 수 없거나 발송 중에 예외나 종료가 나면 선점이 남아 다시 보내지 않는다. 중복보다 누락을 택한 것이다.
@Service
@RequiredArgsConstructor
public class SendClosingReminderService implements SendClosingReminderUseCase {
    private final ClaimClosingReminderUseCase claimClosingReminderUseCase;
    private final CompleteClosingReminderUseCase completeClosingReminderUseCase;
    private final ReleaseClosingReminderUseCase releaseClosingReminderUseCase;
    private final SendNotificationUseCase sendNotificationUseCase;

    @Override
    public void send(SendClosingReminderCommand command) {
        ClosingReminderCommand reminder = ClosingReminderCommand.from(command);
        if (!claimClosingReminderUseCase.claim(reminder)) {
            return;
        }

        switch (sendNotificationUseCase
                .send(SendNotificationCommand.closingReminder(command))
                .pushResult()) {
            case DELIVERED -> completeClosingReminderUseCase.complete(reminder);
            case FAILED -> releaseClosingReminderUseCase.release(reminder);
            case TOKEN_EXPIRED, UNKNOWN -> {}
        }
    }
}
