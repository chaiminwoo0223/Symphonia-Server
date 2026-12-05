package com.symphonia.gathering.application.event;

import com.symphonia.gathering.domain.entity.Gathering;

// "보냈어요" 요청 하나가 분담금을 하나라도 바꾼 경우에만 한 번 발행한다. paidToHost는 모임장이 그 분담금의 결제자인지다.
public record SharesSentEvent(
        Long gatheringId, String gatheringName, Long hostMemberId, boolean paidToHost) {
    public static SharesSentEvent of(Gathering gathering, Long payerParticipantId) {
        return new SharesSentEvent(
                gathering.getId(),
                gathering.getName(),
                gathering.getHostMemberId(),
                gathering.isHostParticipant(payerParticipantId));
    }
}
