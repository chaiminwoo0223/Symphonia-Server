package com.symphonia.gathering.application.usecase;

import com.symphonia.gathering.application.dto.query.VerifyGatheringJoinableQuery;

// 모임 행을 잠그지 않고 참여할 수 있는지 확인한다. 참여할 수 없으면 예외로 알린다.
// 통과해도 참여가 보장되지 않으므로, 저장하는 쪽은 모임 행을 잠그고 다시 검증한다.
public interface VerifyGatheringJoinableUseCase {
    void verify(VerifyGatheringJoinableQuery query);
}
