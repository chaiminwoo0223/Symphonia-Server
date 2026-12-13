package com.symphonia.notification.application.dto.command;

import com.symphonia.gathering.application.event.SharesSentEvent;
import com.symphonia.notification.domain.vo.NotificationType;

public record SendNotificationCommand(
        Long memberId,
        NotificationType type,
        Long gatheringId,
        String gatheringName,
        boolean recordingExtended,
        boolean settlementRecorded) {
    public static SendNotificationCommand closingReminder(SendClosingReminderCommand command) {
        return new SendNotificationCommand(
                command.hostMemberId(),
                command.type(),
                command.gatheringId(),
                command.gatheringName(),
                command.recordingExtended(),
                command.settlementRecorded());
    }

    public static SendNotificationCommand sharesSent(SharesSentEvent event) {
        return new SendNotificationCommand(
                event.hostMemberId(),
                NotificationType.SHARES_SENT,
                event.gatheringId(),
                event.gatheringName(),
                false,
                false);
    }
}
