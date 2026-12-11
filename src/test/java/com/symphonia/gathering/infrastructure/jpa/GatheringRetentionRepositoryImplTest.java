package com.symphonia.gathering.infrastructure.jpa;

import static com.symphonia.common.helper.ConcurrencyHelper.await;
import static org.assertj.core.api.Assertions.assertThat;

import com.symphonia.RepositoryTest;
import com.symphonia.gathering.domain.entity.Gathering;
import com.symphonia.gathering.domain.entity.Participant;
import com.symphonia.gathering.domain.entity.Settlement;
import com.symphonia.gathering.domain.repository.GatheringRepository;
import com.symphonia.gathering.domain.repository.GatheringRetentionRepository;
import com.symphonia.gathering.domain.repository.SettlementRepository;
import com.symphonia.gathering.domain.vo.GatheringRetention;
import com.symphonia.gathering.domain.vo.SplitMethod;
import com.symphonia.gathering.fixture.GatheringFixture;
import com.symphonia.gathering.fixture.ParticipantFixture;
import com.symphonia.gathering.fixture.SettlementFixture;
import com.symphonia.gathering.infrastructure.crypto.GatheringMasterKey;
import com.symphonia.gathering.infrastructure.crypto.config.GatheringCryptoConfig;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Import({
    GatheringRetentionRepositoryImpl.class,
    SettlementRepositoryImpl.class,
    GatheringRepositoryImpl.class,
    GatheringDataKeyLoader.class,
    GatheringMasterKey.class,
    GatheringCryptoConfig.class
})
class GatheringRetentionRepositoryImplTest extends RepositoryTest {

    // GatheringFixture가 모임을 여는 시각이다.
    private static final LocalDateTime OPENED_AT = LocalDateTime.of(2026, 10, 27, 18, 0);
    private static final LocalDateTime MAX_DELETES_AT = OPENED_AT.plusDays(29);
    private static final Long OTHER_HOST_MEMBER_ID = 99L;
    private static final Long NO_GATHERING_MEMBER_ID = 98L;

    @Autowired private GatheringRetentionRepository gatheringRetentionRepository;
    @Autowired private GatheringRepository gatheringRepository;
    @Autowired private SettlementRepository settlementRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long gatheringId;
    private Long roundId;
    private Long kimId;
    private Long leeId;

    @BeforeEach
    void setUp() {
        Gathering gathering =
                saveInTransaction(
                        GatheringFixture.FRIDAY_DINNER.createWithParticipants(
                                List.of(
                                        ParticipantFixture.KIM.create(),
                                        ParticipantFixture.LEE.create())));
        List<Long> participantIds =
                gathering.getParticipants().stream().map(Participant::getId).toList();
        gatheringId = gathering.getId();
        roundId = gathering.getRounds().getFirst().getId();
        kimId = participantIds.get(0);
        leeId = participantIds.get(1);
    }

    @Nested
    @DisplayName("findByParticipantId 메서드는")
    class FindByParticipantId {

        @Test
        @DisplayName("취소한 정산 건까지 읽고, 분담금 상태를 바꾼 시각을 저장했다가 읽어 파기 시각을 계산한다")
        void shouldCalculateDeletesAtFromSavedStatusChangedAt() {
            // given
            LocalDateTime sentAt = OPENED_AT.plusDays(5);
            LocalDateTime cancelledAt = OPENED_AT.plusDays(6);
            Settlement sent = recordDinner();
            sent.markShareSent(leeId, sentAt);
            settlementRepository.save(sent);
            Settlement cancelled = recordDinner();
            cancelled.cancel(cancelledAt);
            settlementRepository.save(cancelled);
            clearPersistenceContext();

            // when
            GatheringRetention result =
                    gatheringRetentionRepository.findByParticipantId(leeId).orElseThrow();

            // then
            assertThat(result.gatheringId()).isEqualTo(gatheringId);
            assertThat(result.deletesAt()).isEqualTo(cancelledAt.plusDays(7));
            assertThat(result.dataKeyDiscarded()).isFalse();
        }

        @Test
        @DisplayName("기록 기간 뒤의 수정으로 정산이 끝났으면 수정한 시각의 7일 뒤를 파기 시각으로 반환한다")
        void shouldCalculateDeletesAtFromUpdatedAt() {
            // given: 다른 참여자의 분담금을 0원으로 고쳐 상태를 바꾼 시각 없이 정산이 끝난 상태
            LocalDateTime updatedAt = OPENED_AT.plusDays(10);
            Settlement updated = recordDinner();
            updated.update(
                    roundId,
                    SplitMethod.of(10_000L, kimId, List.of(kimId, leeId), Map.of(leeId, 0L)),
                    updatedAt);
            settlementRepository.save(updated);
            clearPersistenceContext();

            // when
            GatheringRetention result =
                    gatheringRetentionRepository.findByParticipantId(leeId).orElseThrow();

            // then
            assertThat(result.deletesAt()).isEqualTo(updatedAt.plusDays(7));
        }

        @Test
        @DisplayName("미입금 분담금이 남았으면 모임을 연 지 29일 뒤를 파기 시각으로 반환한다")
        void shouldReturnMaxDeletesAtWhenUnpaidSharesRemain() {
            // given
            recordDinner();
            clearPersistenceContext();

            // when
            GatheringRetention result =
                    gatheringRetentionRepository.findByParticipantId(leeId).orElseThrow();

            // then
            assertThat(result.deletesAt()).isEqualTo(MAX_DELETES_AT);
        }

        @Test
        @DisplayName("기록 기간을 연장한 모임이면 연장한 기록 기간이 끝나고 7일 뒤를 파기 시각으로 반환한다")
        void shouldCalculateDeletesAtFromExtendedRecordingPeriod() {
            // given
            gatheringRepository.markRecordingExtended(gatheringId);
            clearPersistenceContext();

            // when
            GatheringRetention result =
                    gatheringRetentionRepository.findByParticipantId(leeId).orElseThrow();

            // then
            assertThat(result.deletesAt()).isEqualTo(OPENED_AT.plusHours(96).plusDays(7));
        }

        @Test
        @DisplayName("데이터 키를 지운 모임이면 참여자를 복호화하지 않고 데이터 키를 지운 것으로 반환한다")
        void shouldReturnDataKeyDiscardedWithoutDecrypting() {
            // given
            gatheringRepository.discardDataKey(gatheringId);

            // when
            GatheringRetention result =
                    gatheringRetentionRepository.findByParticipantId(leeId).orElseThrow();

            // then
            assertThat(result.dataKeyDiscarded()).isTrue();
            assertThat(result.isExpired(OPENED_AT)).isTrue();
        }
    }

    @Nested
    @DisplayName("findAllByHostMemberId 메서드는")
    class FindAllByHostMemberId {

        @Test
        @DisplayName("회원이 모임장인 모임만 읽고 취소한 정산 건까지 읽어 파기 시각을 계산해 반환한다")
        void shouldReturnRetentionsOfHostGatheringsOnly() {
            // given
            LocalDateTime cancelledAt = OPENED_AT.plusDays(6);
            Settlement cancelled = recordDinner();
            cancelled.cancel(cancelledAt);
            settlementRepository.save(cancelled);
            Long otherHostGatheringId =
                    saveInTransaction(
                                    GatheringFixture.FRIDAY_DINNER
                                            .createWithHostMemberIdAndOpenedAt(
                                                    OTHER_HOST_MEMBER_ID, OPENED_AT))
                            .getId();
            clearPersistenceContext();

            // when
            List<GatheringRetention> result =
                    gatheringRetentionRepository.findAllByHostMemberId(
                            GatheringFixture.FRIDAY_DINNER.getHostMemberId());

            // then
            assertThat(result)
                    .extracting(GatheringRetention::gatheringId)
                    .contains(gatheringId)
                    .doesNotContain(otherHostGatheringId);
            assertThat(result)
                    .filteredOn(retention -> retention.gatheringId().equals(gatheringId))
                    .singleElement()
                    .extracting(GatheringRetention::deletesAt)
                    .isEqualTo(cancelledAt.plusDays(7));
        }

        @Test
        @DisplayName("모임을 연 적 없는 회원이면 빈 목록을 반환한다")
        void shouldReturnEmptyWhenMemberHostsNoGathering() {
            // when
            List<GatheringRetention> result =
                    gatheringRetentionRepository.findAllByHostMemberId(NO_GATHERING_MEMBER_ID);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("findAllOpenedUntil 메서드는")
    class FindAllOpenedUntil {

        @Test
        @DisplayName("기준 시각에 연 모임을 취소한 정산 건까지 읽어 파기 시각을 계산해 반환한다")
        void shouldReturnRetentionOfGatheringOpenedAtBoundary() {
            // given
            LocalDateTime cancelledAt = OPENED_AT.plusDays(6);
            Settlement cancelled = recordDinner();
            cancelled.cancel(cancelledAt);
            settlementRepository.save(cancelled);
            clearPersistenceContext();

            // when
            List<GatheringRetention> result =
                    gatheringRetentionRepository.findAllOpenedUntil(OPENED_AT);

            // then
            assertThat(result)
                    .filteredOn(retention -> retention.gatheringId().equals(gatheringId))
                    .singleElement()
                    .extracting(GatheringRetention::deletesAt)
                    .isEqualTo(cancelledAt.plusDays(7));
        }

        @Test
        @DisplayName("기준 시각보다 1초 뒤에 연 모임은 읽지 않는다")
        void shouldNotReturnGatheringOpenedAfterBoundary() {
            // when
            List<GatheringRetention> result =
                    gatheringRetentionRepository.findAllOpenedUntil(OPENED_AT.minusSeconds(1));

            // then
            assertThat(result)
                    .extracting(GatheringRetention::gatheringId)
                    .doesNotContain(gatheringId);
        }

        @Test
        @DisplayName("데이터 키를 지운 모임은 데이터 키를 지운 것으로 반환한다")
        void shouldReturnDataKeyDiscarded() {
            // given
            gatheringRepository.discardDataKey(gatheringId);

            // when
            List<GatheringRetention> result =
                    gatheringRetentionRepository.findAllOpenedUntil(OPENED_AT);

            // then
            assertThat(result)
                    .filteredOn(retention -> retention.gatheringId().equals(gatheringId))
                    .singleElement()
                    .extracting(GatheringRetention::dataKeyDiscarded)
                    .isEqualTo(true);
        }
    }

    @Nested
    @DisplayName("findByGatheringIdForUpdate 메서드는")
    class FindByGatheringIdForUpdate {

        @Nested
        @DisplayName("다른 트랜잭션이 모임을 잠그지 않은 경우")
        class WhenGatheringNotLocked {

            @Test
            @DisplayName("정산 건이 없는 모임도 파기 시각을 계산해 반환한다")
            void shouldReturnRetentionOfGatheringWithoutSettlements() {
                // when
                GatheringRetention result =
                        gatheringRetentionRepository
                                .findByGatheringIdForUpdate(gatheringId)
                                .orElseThrow();

                // then
                assertThat(result.deletesAt()).isEqualTo(OPENED_AT.plusHours(48).plusDays(7));
            }
        }

        @Nested
        @DisplayName("다른 트랜잭션이 모임을 잠근 경우")
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        class WhenGatheringLocked {

            private final CountDownLatch locked = new CountDownLatch(1);
            private final CountDownLatch read = new CountDownLatch(1);
            private CompletableFuture<Void> lockHolder;

            // 잠근 트랜잭션을 끝낸 뒤 테스트 트랜잭션 없이 커밋한 모임의 행을 지운다.
            @AfterEach
            void tearDown() throws Exception {
                read.countDown();
                lockHolder.get(10, TimeUnit.SECONDS);
                jdbcTemplate.update(
                        "DELETE FROM gathering_round WHERE gathering_id = ?", gatheringId);
                jdbcTemplate.update("DELETE FROM participant WHERE gathering_id = ?", gatheringId);
                jdbcTemplate.update(
                        "DELETE FROM gathering_data_key WHERE gathering_id = ?", gatheringId);
                jdbcTemplate.update("DELETE FROM gathering WHERE id = ?", gatheringId);
            }

            @Test
            @DisplayName("기다리지 않고 빈 값을 반환한다")
            void shouldReturnEmptyWithoutWaiting() {
                // given
                lockHolder = CompletableFuture.runAsync(this::holdGatheringLock);
                await(locked);

                // when
                Optional<GatheringRetention> result =
                        transactionTemplate.execute(
                                _ ->
                                        gatheringRetentionRepository.findByGatheringIdForUpdate(
                                                gatheringId));

                // then
                assertThat(result).isEmpty();
            }

            // 테스트가 읽기를 마칠 때까지 모임을 잠근 채로 둔다.
            private void holdGatheringLock() {
                transactionTemplate.executeWithoutResult(
                        _ -> {
                            jdbcTemplate.queryForList(
                                    "SELECT id FROM gathering WHERE id = ? FOR UPDATE",
                                    gatheringId);
                            locked.countDown();
                            await(read);
                        });
            }
        }
    }

    private Settlement recordDinner() {
        return settlementRepository.save(
                SettlementFixture.DINNER.create(
                        gatheringId, roundId, kimId, List.of(kimId, leeId)));
    }

    // 1차 캐시를 비워 다음 조회가 DB에서 다시 읽게 한다.
    private void clearPersistenceContext() {
        entityManager.flush();
        entityManager.clear();
    }

    // 저장소는 부른 쪽의 트랜잭션을 전제로 하므로, 테스트 트랜잭션 없이 도는 중첩 클래스의 준비도 트랜잭션 안에서 저장한다.
    private Gathering saveInTransaction(Gathering gathering) {
        return transactionTemplate.execute(_ -> gatheringRepository.save(gathering));
    }
}
