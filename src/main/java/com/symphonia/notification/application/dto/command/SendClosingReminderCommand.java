package com.symphonia.notification.application.dto.command;

import com.symphonia.notification.application.dto.result.ClosingRemindersResult;
import com.symphonia.notification.domain.vo.NotificationType;
import java.time.LocalDateTime;

public record SendClosingReminderCommand(
        Long hostMemberId,
        Long gatheringId,
        String gatheringName,
        LocalDateTime recordingClosesAt,
        boolean recordingExtended,
        boolean settlementRecorded,
        NotificationType type) {
    public static SendClosingReminderCommand from(ClosingRemindersResult.Reminder reminder) {
        return new SendClosingReminderCommand(
                reminder.hostMemberId(),
                reminder.gatheringId(),
                reminder.gatheringName(),
                reminder.recordingClosesAt(),
                reminder.recordingExtended(),
                reminder.settlementRecorded(),
                reminder.type());
    }
}
