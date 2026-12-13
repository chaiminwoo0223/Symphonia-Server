package com.symphonia.gathering.domain.vo;

import com.symphonia.gathering.domain.policy.GatheringPolicy;
import java.time.LocalDateTime;

// 기록 마감이 가까운 모임이다. settlementRecorded는 취소하지 않은 정산 건이 있는지다. 참여자를 복호화하지 않고 읽는다.
public record ClosingGathering(
        Long gatheringId,
        Long hostMemberId,
        String name,
        LocalDateTime openedAt,
        boolean recordingExtended,
        boolean settlementRecorded) {
    public LocalDateTime getRecordingClosesAt() {
        return GatheringPolicy.recordingClosesAt(openedAt, recordingExtended);
    }
}
