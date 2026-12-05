package com.symphonia.gathering.application.event;

// 모임의 행을 지울 때 같은 트랜잭션에서 발행한다. 모임을 id로 가리키는 다른 도메인의 행을 함께 지우는 데 쓴다.
public record GatheringPurgedEvent(Long gatheringId) {}
