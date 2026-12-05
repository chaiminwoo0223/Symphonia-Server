package com.symphonia.gathering.fixture;

import com.symphonia.gathering.domain.entity.Gathering;
import com.symphonia.gathering.domain.entity.GatheringRound;
import com.symphonia.gathering.domain.entity.Participant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum GatheringFixture {
    FRIDAY_DINNER(1L, "금요일 회식");

    private static final LocalDateTime OPENED_AT = LocalDateTime.of(2026, 10, 27, 18, 0);

    private final Long hostMemberId;
    private final String name;

    public Gathering create() {
        return createWithParticipants(List.of());
    }

    public Gathering createWithParticipants(List<Participant> participants) {
        return Gathering.builder()
                .hostMemberId(hostMemberId)
                .name(name)
                .openedAt(OPENED_AT)
                .participants(participants)
                .rounds(List.of(GatheringRoundFixture.FIRST.createNew()))
                .build();
    }

    public Gathering createWithHostMemberIdAndOpenedAt(Long hostMemberId, LocalDateTime openedAt) {
        return Gathering.open(hostMemberId, UUID.randomUUID(), name, openedAt);
    }

    public Gathering createWithIdAndOpenedAt(Long id, LocalDateTime openedAt) {
        return createWithIdAndOpenedAt(id, openedAt, List.of());
    }

    public Gathering createWithIdAndOpenedAt(
            Long id, LocalDateTime openedAt, List<Participant> participants) {
        return createWithRounds(
                id, openedAt, participants, List.of(GatheringRoundFixture.FIRST.create()));
    }

    // 기록 기간을 연장한 모임이다.
    public Gathering createExtendedWithIdAndOpenedAt(Long id, LocalDateTime openedAt) {
        return createExtendedWithRounds(
                id, openedAt, List.of(), List.of(GatheringRoundFixture.FIRST.create()));
    }

    public Gathering createExtendedWithRounds(
            Long id,
            LocalDateTime openedAt,
            List<Participant> participants,
            List<GatheringRound> rounds) {
        return Gathering.builder()
                .id(id)
                .hostMemberId(hostMemberId)
                .name(name)
                .openedAt(openedAt)
                .recordingExtended(true)
                .participants(participants)
                .rounds(rounds)
                .build();
    }

    public Gathering createWithRounds(
            Long id,
            LocalDateTime openedAt,
            List<Participant> participants,
            List<GatheringRound> rounds) {
        return Gathering.builder()
                .id(id)
                .hostMemberId(hostMemberId)
                .name(name)
                .openedAt(openedAt)
                .participants(participants)
                .rounds(rounds)
                .build();
    }

    // 모임장이 직접 참여한 모임이다.
    public Gathering createWithHostParticipant(
            Long id,
            LocalDateTime openedAt,
            List<Participant> participants,
            List<GatheringRound> rounds,
            Long hostParticipantId) {
        return Gathering.builder()
                .id(id)
                .hostMemberId(hostMemberId)
                .hostParticipantId(hostParticipantId)
                .name(name)
                .openedAt(openedAt)
                .participants(participants)
                .rounds(rounds)
                .build();
    }
}
