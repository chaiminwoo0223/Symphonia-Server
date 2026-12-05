package com.symphonia.notification.application.usecase;

import com.symphonia.notification.application.dto.command.ClosingReminderCommand;

public interface CompleteClosingReminderUseCase {
    void complete(ClosingReminderCommand command);
}
