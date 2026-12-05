package com.symphonia.notification.application.usecase;

import com.symphonia.notification.application.dto.command.ClosingReminderCommand;

public interface ClaimClosingReminderUseCase {
    // 선점했으면 true다. 이미 선점했거나 보낸 알림이면 false다.
    boolean claim(ClosingReminderCommand command);
}
