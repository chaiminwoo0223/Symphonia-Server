package com.symphonia.notification.domain.policy;

public enum DeviceTokenPolicy {
    ;

    // 가짜 토큰이 쌓이면 보낼 때마다 모두 시도하므로, 한 사람이 쓸 만한 기기 수로 제한한다.
    public static final int MAX_TOKENS_PER_MEMBER = 10;
}
