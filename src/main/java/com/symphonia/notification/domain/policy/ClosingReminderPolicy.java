package com.symphonia.notification.domain.policy;

import com.symphonia.notification.domain.vo.NotificationType;
import java.time.Duration;
import java.time.LocalDateTime;

public enum ClosingReminderPolicy {
    ;

    // 마감까지 이 시간 이하로 남으면 첫 알림 대상이 된다.
    public static final Duration WINDOW = Duration.ofHours(24);

    // 발송이 밀려도 스케줄러가 오래 붙잡히지 않도록 한 주기에 보내는 건수를 제한한다.
    public static final int MAX_REMINDERS_PER_CYCLE = 50;

    // 마감까지 이 시간 이하로 남으면 마지막 알림을 보낸다.
    private static final Duration LAST_REMINDER_WINDOW = Duration.ofHours(12);

    // 두 알림의 시각이 모두 지났으면 마지막 알림만 보낸다.
    public static NotificationType typeOf(LocalDateTime recordingClosesAt, LocalDateTime now) {
        return now.isBefore(recordingClosesAt.minus(LAST_REMINDER_WINDOW))
                ? NotificationType.RECORDING_CLOSES_IN_24_HOURS
                : NotificationType.RECORDING_CLOSES_IN_12_HOURS;
    }

    // 정산 건이 있는 모임에는 빠진 차수를 확인하는 마지막 알림만 보낸다.
    public static boolean isSendable(NotificationType type, boolean settlementRecorded) {
        return !settlementRecorded || type == NotificationType.RECORDING_CLOSES_IN_12_HOURS;
    }
}
