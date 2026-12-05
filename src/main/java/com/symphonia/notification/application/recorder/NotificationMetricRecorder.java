package com.symphonia.notification.application.recorder;

import com.symphonia.notification.domain.vo.NotificationType;

// 보낸 알림을 종류별 건수로 남긴다. 개인정보와 식별자는 받지 않는다.
public interface NotificationMetricRecorder {
    void recordSent(NotificationType type);
}
