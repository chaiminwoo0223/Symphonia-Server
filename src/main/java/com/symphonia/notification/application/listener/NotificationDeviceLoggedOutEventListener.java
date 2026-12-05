package com.symphonia.notification.application.listener;

import static org.springframework.transaction.event.TransactionPhase.BEFORE_COMMIT;

import com.symphonia.auth.application.event.DeviceLoggedOutEvent;
import com.symphonia.notification.application.usecase.DeleteDeviceTokenUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

// 로그아웃한 기기에는 알림을 보내지 않는다.
// 커밋 뒤(AFTER_COMMIT)에는 트랜잭션이 이미 끝나 있어 삭제가 반영되지 않으므로 커밋 직전에 처리한다.
// 삭제에 실패하면 로그아웃 요청도 실패해, 앱이 다시 요청할 수 있다.
@Component
@RequiredArgsConstructor
public class NotificationDeviceLoggedOutEventListener {
    private final DeleteDeviceTokenUseCase deleteDeviceTokenUseCase;

    @TransactionalEventListener(phase = BEFORE_COMMIT)
    public void handle(DeviceLoggedOutEvent event) {
        deleteDeviceTokenUseCase.delete(event.deviceToken());
    }
}
