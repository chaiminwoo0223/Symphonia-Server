package com.symphonia.notification.application.usecase;

import com.symphonia.notification.application.dto.command.SendNotificationCommand;
import com.symphonia.notification.application.dto.result.SendNotificationResult;

public interface SendNotificationUseCase {
    SendNotificationResult send(SendNotificationCommand command);
}
