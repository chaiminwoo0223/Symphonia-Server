package com.symphonia.notification.application.recorder;

import com.symphonia.notification.domain.vo.NotificationType;
import com.symphonia.notification.domain.vo.PushResult;

// 보낸 알림은 종류별로, 기기에 보낸 시도는 종류와 결과별로 건수를 남긴다. 개인정보와 식별자는 받지 않는다.
public interface NotificationMetricRecorder {
    void recordSent(NotificationType type);

    void recordPushed(NotificationType type, PushResult result);
}
