package com.symphonia.notification.domain.client;

import com.symphonia.notification.domain.vo.PushMessage;
import com.symphonia.notification.domain.vo.PushResult;

// 발송 실패는 예외가 아니라 결과로 알린다. 호출하는 쪽이 결과에 따라 재시도 여부와 토큰 삭제를 정한다.
public interface PushClient {
    PushResult send(String deviceToken, PushMessage message);
}
