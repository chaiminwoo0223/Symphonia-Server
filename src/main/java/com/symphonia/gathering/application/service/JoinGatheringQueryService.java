package com.symphonia.gathering.application.service;

import com.symphonia.common.annotation.QueryService;
import com.symphonia.gathering.application.dto.query.VerifyGatheringJoinableQuery;
import com.symphonia.gathering.application.usecase.VerifyGatheringJoinableUseCase;
import com.symphonia.gathering.domain.entity.Gathering;
import com.symphonia.gathering.domain.exception.GatheringNotFoundException;
import com.symphonia.gathering.domain.exception.JoinTokenNotFoundException;
import com.symphonia.gathering.domain.policy.GatheringPolicy;
import com.symphonia.gathering.domain.repository.GatheringJoinTokenRepository;
import com.symphonia.gathering.domain.repository.GatheringRepository;
import com.symphonia.gathering.domain.repository.GatheringRetentionRepository;
import com.symphonia.gathering.domain.repository.ParticipantGoogleSubjectRepository;
import com.symphonia.gathering.domain.vo.PhoneNumber;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@QueryService
@RequiredArgsConstructor
public class JoinGatheringQueryService implements VerifyGatheringJoinableUseCase {
    private final GatheringRepository gatheringRepository;
    private final GatheringJoinTokenRepository gatheringJoinTokenRepository;
    private final ParticipantGoogleSubjectRepository participantGoogleSubjectRepository;
    private final GatheringRetentionRepository gatheringRetentionRepository;
    private final Clock clock;

    // 자리가 남은 모임은 참여자 수만 세고 끝낸다. 성공하는 참여가 같은 검사를 두 번 하지 않게 하기 위해서다.
    @Override
    public void verify(VerifyGatheringJoinableQuery query) {
        Long gatheringId =
                gatheringJoinTokenRepository
                        .findGatheringIdByValue(query.joinToken())
                        .orElseThrow(JoinTokenNotFoundException::new);
        Optional.of(gatheringRepository.countParticipants(gatheringId))
                .filter(GatheringPolicy::isParticipantLimitReached)
                .ifPresent(count -> validateJoinToFullGathering(gatheringId, query));
    }

    private void validateJoinToFullGathering(Long gatheringId, VerifyGatheringJoinableQuery query) {
        LocalDateTime now = LocalDateTime.now(clock);
        gatheringRetentionRepository
                .findByGatheringId(gatheringId)
                .filter(retention -> !retention.isExpired(now))
                .orElseThrow(JoinTokenNotFoundException::new);
        Gathering gathering =
                gatheringRepository
                        .findById(gatheringId)
                        .orElseThrow(GatheringNotFoundException::new);
        boolean joinedByGoogleAccount =
                participantGoogleSubjectRepository.exists(gatheringId, query.googleSubject());
        PhoneNumber phoneNumber = PhoneNumber.from(query.phoneNumber());

        GatheringPolicy.validateJoin(
                gathering.getRecordingClosesAt(),
                now,
                query.consentAgreed(),
                query.consentVersion(),
                joinedByGoogleAccount,
                gathering.hasJoined(phoneNumber),
                gathering.getParticipants().size());
    }
}
