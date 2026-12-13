package com.symphonia.notification.application.dto.result;

import com.symphonia.gathering.application.dto.result.ClosingGatheringsResult;
import com.symphonia.notification.domain.vo.NotificationType;
import java.time.LocalDateTime;
import java.util.List;

public record ClosingRemindersResult(List<Reminder> reminders) {
    public static ClosingRemindersResult of(List<Reminder> reminders) {
        return new ClosingRemindersResult(reminders);
    }

    public record Reminder(
            Long hostMemberId,
            Long gatheringId,
            String gatheringName,
            LocalDateTime recordingClosesAt,
            boolean recordingExtended,
            boolean settlementRecorded,
            NotificationType type) {
        public static Reminder of(
                ClosingGatheringsResult.Gathering gathering, NotificationType type) {
            return new Reminder(
                    gathering.hostMemberId(),
                    gathering.gatheringId(),
                    gathering.name(),
                    gathering.recordingClosesAt(),
                    gathering.recordingExtended(),
                    gathering.settlementRecorded(),
                    type);
        }
    }
}
