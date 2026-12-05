package com.symphonia.notification.application.usecase;

import com.symphonia.notification.application.dto.command.SendClosingReminderCommand;

public interface SendClosingReminderUseCase {
    void send(SendClosingReminderCommand command);
}
