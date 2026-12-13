package com.symphonia.gathering.application.usecase;

import com.symphonia.gathering.application.dto.query.VerifyGatheringJoinableQuery;

// 상한이 찬 모임의 요청을 모임 행을 잠그지 않고 거절한다. 거절할 때는 참여 검증의 순서대로 예외를 알린다. 자리가 남은 모임은 검증하지 않고 통과시킨다.
// 통과해도 참여가 보장되지 않으므로, 저장하는 쪽은 모임 행을 잠그고 다시 검증한다.
public interface VerifyGatheringJoinableUseCase {
    void verify(VerifyGatheringJoinableQuery query);
}
