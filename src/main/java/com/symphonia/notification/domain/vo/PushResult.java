package com.symphonia.notification.domain.vo;

import java.util.List;
import java.util.stream.Stream;

// 발송 한 건의 결과다. 같은 알림을 두 번 보내지 않으려고, 확실한 실패와 결과를 알 수 없는 경우를 나눈다.
public enum PushResult {
    DELIVERED,
    // FCM이 더는 쓸 수 없는 기기 토큰이라고 응답했다. 토큰을 지운다.
    TOKEN_EXPIRED,
    // 보내지 못한 것이 확실하다. 다시 보낼 수 있다.
    FAILED,
    // FCM이 받았는지 알 수 없다. 다시 보내지 않는다.
    UNKNOWN;

    // 여러 기기에 보낸 결과를 알림 하나의 결과로 합친다. 한 대라도 성공하면 성공이고, 성공이 없을 때 알 수 없는 결과가 있으면 알 수 없음이다.
    // 보낸 기기가 없거나 모두 실패, 만료면 실패다.
    public static PushResult combine(List<PushResult> results) {
        return Stream.of(DELIVERED, UNKNOWN).filter(results::contains).findFirst().orElse(FAILED);
    }
}
