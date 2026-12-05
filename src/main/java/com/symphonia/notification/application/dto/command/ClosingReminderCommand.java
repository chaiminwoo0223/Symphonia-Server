package com.symphonia.notification.application.dto.command;

import com.symphonia.notification.domain.vo.NotificationType;
import java.time.LocalDateTime;

public record ClosingReminderCommand(
        Long gatheringId, LocalDateTime recordingClosesAt, NotificationType type) {
    public static ClosingReminderCommand from(SendClosingReminderCommand command) {
        return new ClosingReminderCommand(
                command.gatheringId(), command.recordingClosesAt(), command.type());
    }
}
