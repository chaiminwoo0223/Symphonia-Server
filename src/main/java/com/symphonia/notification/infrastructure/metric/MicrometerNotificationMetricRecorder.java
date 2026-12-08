package com.symphonia.notification.infrastructure.metric;

import com.symphonia.notification.application.recorder.NotificationMetricRecorder;
import com.symphonia.notification.domain.vo.NotificationType;
import com.symphonia.notification.domain.vo.PushResult;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

// 첫 건이 생기기 전에도 지표가 0으로 보이도록, 카운터는 시작할 때 모두 등록한다.
@Component
public class MicrometerNotificationMetricRecorder implements NotificationMetricRecorder {
    private final Map<NotificationType, Counter> sentCounters;
    private final Map<NotificationType, Map<PushResult, Counter>> pushCounters;

    public MicrometerNotificationMetricRecorder(MeterRegistry meterRegistry) {
        sentCounters =
                Arrays.stream(NotificationType.values())
                        .collect(
                                Collectors.toMap(
                                        Function.identity(),
                                        type -> sentCounter(meterRegistry, type)));
        pushCounters =
                Arrays.stream(NotificationType.values())
                        .collect(
                                Collectors.toMap(
                                        Function.identity(),
                                        type -> pushCountersOf(meterRegistry, type)));
    }

    @Override
    public void recordSent(NotificationType type) {
        sentCounters.get(type).increment();
    }

    @Override
    public void recordPushed(NotificationType type, PushResult result) {
        pushCounters.get(type).get(result).increment();
    }

    private static Counter sentCounter(MeterRegistry meterRegistry, NotificationType type) {
        return Counter.builder("symphonia.notification.sent")
                .description("기기 한 대 이상에 보낸 알림 수")
                .tag("type", type.name().toLowerCase(Locale.ROOT))
                .register(meterRegistry);
    }

    private static Map<PushResult, Counter> pushCountersOf(
            MeterRegistry meterRegistry, NotificationType type) {
        return Arrays.stream(PushResult.values())
                .collect(
                        Collectors.toMap(
                                Function.identity(),
                                result -> pushCounter(meterRegistry, type, result)));
    }

    private static Counter pushCounter(
            MeterRegistry meterRegistry, NotificationType type, PushResult result) {
        return Counter.builder("symphonia.notification.pushes")
                .description("기기에 알림을 보낸 시도 수")
                .tag("type", type.name().toLowerCase(Locale.ROOT))
                .tag("result", result.name().toLowerCase(Locale.ROOT))
                .register(meterRegistry);
    }
}
