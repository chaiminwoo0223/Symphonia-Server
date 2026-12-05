package com.symphonia.notification.application.listener;

import static org.springframework.transaction.event.TransactionPhase.BEFORE_COMMIT;

import com.symphonia.member.application.event.MemberDeletedEvent;
import com.symphonia.notification.application.usecase.DeleteMemberDeviceTokensUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

// 기기 토큰 삭제는 회원 삭제와 같은 DB를 바꾸므로 커밋 직전에 같은 트랜잭션에서 처리한다.
@Component
@RequiredArgsConstructor
public class NotificationMemberDeletedEventListener {
    private final DeleteMemberDeviceTokensUseCase deleteMemberDeviceTokensUseCase;

    @TransactionalEventListener(phase = BEFORE_COMMIT)
    public void handle(MemberDeletedEvent event) {
        deleteMemberDeviceTokensUseCase.deleteAllOfMember(event.memberId());
    }
}
