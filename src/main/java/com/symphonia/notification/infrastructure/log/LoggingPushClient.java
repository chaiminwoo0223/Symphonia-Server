package com.symphonia.notification.infrastructure.log;

import com.symphonia.notification.domain.client.PushClient;
import com.symphonia.notification.domain.vo.PushMessage;
import com.symphonia.notification.domain.vo.PushResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Firebase 키가 없는 환경에서 쓰는 대체 구현체다. 보내지 않고 성공으로 알린다.
// 로그에는 기기 토큰과 모임 이름을 남기지 않는다.
@Slf4j
@Component
@ConditionalOnProperty(
        name = "notification.fcm.enabled",
        havingValue = "false",
        matchIfMissing = true)
public class LoggingPushClient implements PushClient {
    @Override
    public PushResult send(String deviceToken, PushMessage message) {
        log.info(
                "[Notification] gatheringId={} type={} 발송 생략",
                message.gatheringId(),
                message.type());

        return PushResult.DELIVERED;
    }
}
