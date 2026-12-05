package com.symphonia.notification.domain.vo;

// 발송 한 건의 결과다. 같은 알림을 두 번 보내지 않으려고, 확실한 실패와 결과를 알 수 없는 경우를 나눈다.
public enum PushResult {
    DELIVERED,
    // FCM이 더는 쓸 수 없는 기기 토큰이라고 응답했다. 토큰을 지운다.
    TOKEN_EXPIRED,
    // 보내지 못한 것이 확실하다. 다시 보낼 수 있다.
    FAILED,
    // FCM이 받았는지 알 수 없다. 다시 보내지 않는다.
    UNKNOWN
}
