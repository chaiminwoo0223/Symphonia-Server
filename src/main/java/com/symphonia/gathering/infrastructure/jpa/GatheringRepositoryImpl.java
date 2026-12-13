package com.symphonia.gathering.infrastructure.jpa;

import com.symphonia.gathering.domain.entity.Gathering;
import com.symphonia.gathering.domain.entity.GatheringRound;
import com.symphonia.gathering.domain.entity.Participant;
import com.symphonia.gathering.domain.policy.GatheringPolicy;
import com.symphonia.gathering.domain.repository.GatheringRepository;
import com.symphonia.gathering.domain.vo.ClosingGathering;
import com.symphonia.gathering.domain.vo.HostedGathering;
import com.symphonia.gathering.infrastructure.crypto.GatheringDataKey;
import com.symphonia.gathering.infrastructure.crypto.GatheringMasterKey;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class GatheringRepositoryImpl implements GatheringRepository {
    private final GatheringJpaRepository gatheringJpaRepository;
    private final ParticipantJpaRepository participantJpaRepository;
    private final GatheringRoundJpaRepository gatheringRoundJpaRepository;
    private final GatheringDataKeyJpaRepository gatheringDataKeyJpaRepository;
    private final GatheringMasterKey gatheringMasterKey;
    private final GatheringDataKeyLoader gatheringDataKeyLoader;

    @Override
    public Gathering save(Gathering gathering) {
        GatheringJpaEntity savedGathering =
                gatheringJpaRepository.save(GatheringJpaEntity.from(gathering));
        Long gatheringId = savedGathering.getId();
        GatheringDataKey dataKey =
                gathering.getId() == null
                        ? createDataKey(gatheringId)
                        : gatheringDataKeyLoader.load(gatheringId);

        List<ParticipantJpaEntity> participantEntities =
                gathering.getParticipants().stream()
                        .filter(participant -> participant.getId() == null)
                        .map(
                                participant ->
                                        ParticipantJpaEntity.from(
                                                participant, gatheringId, dataKey))
                        .toList();

        gathering.getRounds().stream()
                .filter(round -> round.getId() == null)
                .forEach(
                        round ->
                                gatheringRoundJpaRepository.insertIfAbsent(
                                        gatheringId, round.getNumber()));

        try {
            List<ParticipantJpaEntity> savedParticipants =
                    participantJpaRepository.saveAll(participantEntities);
            List<Participant> participants =
                    Stream.concat(
                                    gathering.getParticipants().stream()
                                            .filter(participant -> participant.getId() != null),
                                    savedParticipants.stream()
                                            .map(
                                                    participantEntity ->
                                                            participantEntity.toDomain(dataKey)))
                            .toList();

            return savedGathering.toDomain(participants, findRounds(gatheringId));
        } catch (DataIntegrityViolationException e) {
            GatheringPolicy.validatePhoneNumberNotUsed(isPhoneNumberViolation(e));
            throw e;
        }
    }

    // 모임 행은 요청 id 충돌 없이 넣었을 때만 만들어지고, 그때만 데이터 키와 1차를 만든다.
    @Override
    public Optional<Gathering> saveIfAbsent(Gathering gathering) {
        return gatheringJpaRepository
                .insertIfAbsent(
                        gathering.getHostMemberId(),
                        gathering.getName(),
                        gathering.getOpenedAt(),
                        gathering.getClientRequestId())
                .map(
                        gatheringId -> {
                            createDataKey(gatheringId);
                            gathering
                                    .getRounds()
                                    .forEach(
                                            round ->
                                                    gatheringRoundJpaRepository.insertIfAbsent(
                                                            gatheringId, round.getNumber()));

                            return findById(gatheringId).orElseThrow();
                        });
    }

    @Override
    public Optional<Gathering> findByHostMemberIdAndClientRequestId(
            Long hostMemberId, UUID clientRequestId) {
        return gatheringJpaRepository
                .findByHostMemberIdAndClientRequestId(hostMemberId, clientRequestId)
                .map(this::toDomain);
    }

    @Override
    public Optional<Gathering> findById(Long gatheringId) {
        return gatheringJpaRepository.findById(gatheringId).map(this::toDomain);
    }

    @Override
    public int countParticipants(Long gatheringId) {
        return participantJpaRepository.countByGatheringIdAndWithdrawnAtIsNull(gatheringId);
    }

    @Override
    public Optional<Gathering> findByIdForUpdate(Long gatheringId) {
        return gatheringJpaRepository.findByIdForUpdate(gatheringId).map(this::toDomain);
    }

    @Override
    public Optional<Gathering> findByParticipantId(Long participantId) {
        return participantJpaRepository
                .findById(participantId)
                .flatMap(participant -> findById(participant.getGatheringId()));
    }

    @Override
    public Optional<Gathering> findByParticipantIdForUpdate(Long participantId) {
        return participantJpaRepository
                .findById(participantId)
                .flatMap(participant -> findByIdForUpdate(participant.getGatheringId()));
    }

    @Override
    public Optional<Long> findHostMemberIdByIdForUpdate(Long gatheringId) {
        return gatheringJpaRepository
                .findByIdForUpdate(gatheringId)
                .map(GatheringJpaEntity::getHostMemberId);
    }

    @Override
    public List<HostedGathering> findAllHostedByIds(List<Long> gatheringIds) {
        return gatheringJpaRepository.findAllHostedByIds(gatheringIds);
    }

    @Override
    public List<ClosingGathering> findAllSettleableClosingBetween(
            LocalDateTime from, LocalDateTime to) {
        Duration period = GatheringPolicy.recordingPeriod(false);
        Duration extendedPeriod = GatheringPolicy.recordingPeriod(true);

        return gatheringJpaRepository.findAllSettleableOpenedBetween(
                from.minus(period),
                to.minus(period),
                from.minus(extendedPeriod),
                to.minus(extendedPeriod),
                GatheringPolicy.MIN_SETTLEABLE_PARTICIPANT_COUNT);
    }

    @Override
    public void updateName(Long gatheringId, String name) {
        gatheringJpaRepository.updateName(gatheringId, name);
    }

    @Override
    public void markRecordingExtended(Long gatheringId) {
        gatheringJpaRepository.markRecordingExtended(gatheringId);
    }

    @Override
    public void markHostParticipant(Long gatheringId, Long participantId) {
        gatheringJpaRepository.updateHostParticipantId(gatheringId, participantId);
    }

    @Override
    public void clearHostParticipant(Long gatheringId, Long participantId) {
        gatheringJpaRepository.clearHostParticipantId(gatheringId, participantId);
    }

    @Override
    public void updateParticipant(Long gatheringId, Participant participant) {
        GatheringDataKey dataKey = gatheringDataKeyLoader.load(gatheringId);
        String phoneNumber = participant.getPhoneNumber().value();

        try {
            participantJpaRepository.updateNameAndPhoneNumberById(
                    participant.getId(),
                    dataKey.encrypt(participant.getName()),
                    dataKey.encrypt(phoneNumber),
                    dataKey.hmac(phoneNumber));
        } catch (DataIntegrityViolationException e) {
            GatheringPolicy.validatePhoneNumberNotUsed(isPhoneNumberViolation(e));
            throw e;
        }
    }

    @Override
    public void deleteParticipant(Long participantId) {
        participantJpaRepository.deleteParticipantById(participantId);
    }

    @Override
    public void anonymizeParticipant(Long participantId, LocalDateTime withdrawnAt) {
        participantJpaRepository.anonymizeParticipantById(participantId, withdrawnAt);
    }

    @Override
    public void discardDataKey(Long gatheringId) {
        gatheringDataKeyJpaRepository.deleteAllByGatheringId(gatheringId);
    }

    // 참여 토큰, 개인 링크 토큰, 피드백 제출 표시, 정산 건, 모임 페어링은 부른 쪽이 먼저 지운다. 데이터 키는 파기 1단계에서 이미 지웠다.
    // 차수는 정산 건이 참조하므로 정산 건을 지운 뒤인 여기서 지운다.
    @Override
    public void delete(Long gatheringId) {
        gatheringRoundJpaRepository.deleteAllByGatheringId(gatheringId);
        participantJpaRepository.deleteAllByGatheringId(gatheringId);
        gatheringJpaRepository.deleteGathering(gatheringId);
    }

    private GatheringDataKey createDataKey(Long gatheringId) {
        GatheringDataKey dataKey = GatheringDataKey.generate();
        gatheringDataKeyJpaRepository.save(
                GatheringDataKeyJpaEntity.of(gatheringId, gatheringMasterKey.wrap(dataKey)));

        return dataKey;
    }

    // 같은 휴대폰으로 동시에 참여하면 Service의 중복 검사를 둘 다 통과하므로 unique 제약 위반으로 구분한다.
    private boolean isPhoneNumberViolation(DataIntegrityViolationException e) {
        return e.getCause() instanceof ConstraintViolationException violation
                && "uk_participant_phone_number".equalsIgnoreCase(violation.getConstraintName());
    }

    private Gathering toDomain(GatheringJpaEntity gatheringEntity) {
        Long gatheringId = gatheringEntity.getId();

        return toDomain(
                gatheringEntity,
                participantJpaRepository.findAllByGatheringIdAndWithdrawnAtIsNullOrderById(
                        gatheringId),
                gatheringDataKeyLoader.load(gatheringId));
    }

    private Gathering toDomain(
            GatheringJpaEntity gatheringEntity,
            List<ParticipantJpaEntity> participantEntities,
            GatheringDataKey dataKey) {
        return gatheringEntity.toDomain(
                participantEntities.stream()
                        .map(participantEntity -> participantEntity.toDomain(dataKey))
                        .toList(),
                findRounds(gatheringEntity.getId()));
    }

    private List<GatheringRound> findRounds(Long gatheringId) {
        return gatheringRoundJpaRepository
                .findAllByGatheringIdOrderByRoundNumber(gatheringId)
                .stream()
                .map(GatheringRoundJpaEntity::toDomain)
                .toList();
    }
}
