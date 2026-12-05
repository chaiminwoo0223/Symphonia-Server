package com.symphonia.notification.domain.vo;

import java.time.LocalDateTime;

// 마감 임박 알림 하나를 가리킨다. 같은 키의 알림은 한 번만 보낸다.
public record ClosingReminderKey(
        Long gatheringId, LocalDateTime recordingClosesAt, NotificationType type) {}
