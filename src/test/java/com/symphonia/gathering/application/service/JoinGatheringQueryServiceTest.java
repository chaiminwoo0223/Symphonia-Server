package com.symphonia.gathering.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.gathering.application.dto.query.VerifyGatheringJoinableQuery;
import com.symphonia.gathering.domain.entity.Gathering;
import com.symphonia.gathering.domain.entity.Participant;
import com.symphonia.gathering.domain.exception.ConsentRequiredException;
import com.symphonia.gathering.domain.exception.GatheringJoinClosedException;
import com.symphonia.gathering.domain.exception.GatheringNotFoundException;
import com.symphonia.gathering.domain.exception.GatheringParticipantCountExceedsLimitException;
import com.symphonia.gathering.domain.exception.JoinTokenNotFoundException;
import com.symphonia.gathering.domain.exception.OutdatedConsentVersionException;
import com.symphonia.gathering.domain.exception.ParticipantAlreadyJoinedException;
import com.symphonia.gathering.domain.exception.ParticipantPhoneNumberAlreadyUsedException;
import com.symphonia.gathering.domain.policy.GatheringPolicy;
import com.symphonia.gathering.domain.repository.GatheringJoinTokenRepository;
import com.symphonia.gathering.domain.repository.GatheringRepository;
import com.symphonia.gathering.domain.repository.GatheringRetentionRepository;
import com.symphonia.gathering.domain.repository.ParticipantGoogleSubjectRepository;
import com.symphonia.gathering.fixture.GatheringFixture;
import com.symphonia.gathering.fixture.GatheringRetentionFixture;
import com.symphonia.gathering.fixture.ParticipantFixture;
import com.symphonia.global.config.TimeConfig;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

@DisplayName("JoinGatheringQueryService 단위 테스트")
class JoinGatheringQueryServiceTest extends UnitTest {

    private static final Long GATHERING_ID = 10L;
    private static final Long PARTICIPANT_ID = 20L;
    private static final String JOIN_TOKEN = "join-token";
    private static final String GOOGLE_SUBJECT = "109876543210987654321";
    private static final String HYPHENATED_PHONE_NUMBER = "010-1234-5678";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 29, 18, 0);

    // 참여 기간은 모임을 만든 지 48시간이 되는 순간 닫힌다.
    // 닫히기 1초 전과 닫히는 순간을 경계로 쓴다.
    private static final LocalDateTime OPEN_PERIOD_OPENED_AT = NOW.minusHours(48).plusSeconds(1);
    private static final LocalDateTime CLOSED_PERIOD_OPENED_AT = NOW.minusHours(48);

    private JoinGatheringQueryService joinGatheringQueryService;

    @Mock private GatheringRepository gatheringRepository;
    @Mock private GatheringJoinTokenRepository gatheringJoinTokenRepository;
    @Mock private ParticipantGoogleSubjectRepository participantGoogleSubjectRepository;
    @Mock private GatheringRetentionRepository gatheringRetentionRepository;

    @BeforeEach
    void setUp() {
        joinGatheringQueryService =
                new JoinGatheringQueryService(
                        gatheringRepository,
                        gatheringJoinTokenRepository,
                        participantGoogleSubjectRepository,
                        gatheringRetentionRepository,
                        Clock.fixed(
                                NOW.atZone(TimeConfig.SERVICE_ZONE).toInstant(),
                                TimeConfig.SERVICE_ZONE));
    }

    @Nested
    @DisplayName("verify 메서드는")
    class Verify {

        @Nested
        @DisplayName("참여할 수 있는 경우")
        class WhenJoinable {

            @Test
            @DisplayName("참여자가 19명이면 모임과 참여자를 읽지 않고 통과시킨다")
            void shouldPassWithoutReadingGatheringWhenRoomLeft() {
                // given
                given(gatheringJoinTokenRepository.findGatheringIdByValue(JOIN_TOKEN))
                        .willReturn(Optional.of(GATHERING_ID));
                givenParticipantCount(GatheringPolicy.MAX_PARTICIPANT_COUNT - 1);
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when
                joinGatheringQueryService.verify(query);

                // then
                then(gatheringRepository).should().countParticipants(GATHERING_ID);
                then(gatheringRepository).shouldHaveNoMoreInteractions();
                then(gatheringRetentionRepository).shouldHaveNoInteractions();
                then(participantGoogleSubjectRepository).shouldHaveNoInteractions();
            }
        }

        @Nested
        @DisplayName("참여 토큰에 해당하는 모임이 없는 경우")
        class WhenJoinTokenNotFound {

            @Test
            @DisplayName("예외를 던지고 모임을 읽지 않는다")
            void shouldThrowJoinTokenNotFoundException() {
                // given
                given(gatheringJoinTokenRepository.findGatheringIdByValue(JOIN_TOKEN))
                        .willReturn(Optional.empty());
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(JoinTokenNotFoundException.class);
                then(gatheringRepository).shouldHaveNoInteractions();
            }
        }

        @Nested
        @DisplayName("모임의 파기 시각이 지난 경우")
        class WhenGatheringExpired {

            @Test
            @DisplayName("상한이 찬 모임이어도 물리 삭제 전에 참여 토큰을 찾지 못한 예외를 던지고 모임을 읽지 않는다")
            void shouldThrowJoinTokenNotFoundException() {
                // given
                given(gatheringJoinTokenRepository.findGatheringIdByValue(JOIN_TOKEN))
                        .willReturn(Optional.of(GATHERING_ID));
                givenParticipantCount(GatheringPolicy.MAX_PARTICIPANT_COUNT);
                givenRetention(GatheringRetentionFixture.EXPIRED);
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(JoinTokenNotFoundException.class);
                then(gatheringRepository).should().countParticipants(GATHERING_ID);
                then(gatheringRepository).shouldHaveNoMoreInteractions();
                then(participantGoogleSubjectRepository).shouldHaveNoInteractions();
            }
        }

        @Nested
        @DisplayName("모임이 존재하지 않는 경우")
        class WhenGatheringNotFound {

            @Test
            @DisplayName("예외를 던진다")
            void shouldThrowGatheringNotFoundException() {
                // given
                given(gatheringJoinTokenRepository.findGatheringIdByValue(JOIN_TOKEN))
                        .willReturn(Optional.of(GATHERING_ID));
                givenParticipantCount(GatheringPolicy.MAX_PARTICIPANT_COUNT);
                givenRetention(GatheringRetentionFixture.RETAINED);
                given(gatheringRepository.findById(GATHERING_ID)).willReturn(Optional.empty());
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(GatheringNotFoundException.class);
            }
        }

        @Nested
        @DisplayName("모임을 만든 지 48시간이 된 경우")
        class WhenRecordingPeriodClosed {

            @Test
            @DisplayName("참여 기간이 끝났다는 예외를 던진다")
            void shouldThrowGatheringJoinClosedException() {
                // given
                givenGathering(
                        GatheringFixture.FRIDAY_DINNER.createWithIdAndOpenedAt(
                                GATHERING_ID,
                                CLOSED_PERIOD_OPENED_AT,
                                participantsOf(GatheringPolicy.MAX_PARTICIPANT_COUNT)));
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(GatheringJoinClosedException.class);
            }
        }

        @Nested
        @DisplayName("개인정보 수집 및 이용에 동의하지 않은 경우")
        class WhenConsentNotAgreed {

            @Test
            @DisplayName("예외를 던진다")
            void shouldThrowConsentRequiredException() {
                // given
                givenJoinableGathering(participantsOf(GatheringPolicy.MAX_PARTICIPANT_COUNT));
                VerifyGatheringJoinableQuery query = query(false, GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(ConsentRequiredException.class);
            }
        }

        @Nested
        @DisplayName("동의 안내 버전이 현재 버전과 다른 경우")
        class WhenConsentVersionOutdated {

            @Test
            @DisplayName("예외를 던진다")
            void shouldThrowOutdatedConsentVersionException() {
                // given
                givenJoinableGathering(participantsOf(GatheringPolicy.MAX_PARTICIPANT_COUNT));
                VerifyGatheringJoinableQuery query = query("2000-01-01");

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(OutdatedConsentVersionException.class);
            }
        }

        @Nested
        @DisplayName("같은 구글 계정으로 이미 참여한 경우")
        class WhenGoogleAccountAlreadyJoined {

            @Test
            @DisplayName("다른 휴대폰이어도 중복으로 보고 예외를 던진다")
            void shouldThrowParticipantAlreadyJoinedException() {
                // given
                givenJoinableGathering(participantsOf(GatheringPolicy.MAX_PARTICIPANT_COUNT));
                given(participantGoogleSubjectRepository.exists(GATHERING_ID, GOOGLE_SUBJECT))
                        .willReturn(true);
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(ParticipantAlreadyJoinedException.class);
            }
        }

        @Nested
        @DisplayName("같은 휴대폰으로 이미 참여한 경우")
        class WhenPhoneNumberAlreadyJoined {

            @Test
            @DisplayName("하이픈을 섞어 입력해도 중복으로 보고 예외를 던진다")
            void shouldThrowParticipantPhoneNumberAlreadyUsedException() {
                // given
                givenJoinableGathering(
                        Stream.concat(
                                        Stream.of(
                                                ParticipantFixture.KIM.createWithId(
                                                        PARTICIPANT_ID)),
                                        participantsOf(GatheringPolicy.MAX_PARTICIPANT_COUNT - 1)
                                                .stream())
                                .toList());
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(ParticipantPhoneNumberAlreadyUsedException.class);
            }
        }

        @Nested
        @DisplayName("참여자가 이미 20명이고 다른 거절 사유가 없는 경우")
        class WhenParticipantCountAtLimit {

            @Test
            @DisplayName("인원 상한을 넘는다는 예외를 던진다")
            void shouldThrowGatheringParticipantCountExceedsLimitException() {
                // given
                givenJoinableGathering(participantsOf(GatheringPolicy.MAX_PARTICIPANT_COUNT));
                VerifyGatheringJoinableQuery query = query(GatheringPolicy.CONSENT_VERSION);

                // when & then
                assertThatThrownBy(() -> joinGatheringQueryService.verify(query))
                        .isInstanceOf(GatheringParticipantCountExceedsLimitException.class);
            }
        }

        // 참여하려는 김철수의 휴대폰과 겹치지 않도록 모두 이영희로 만든다. id만 서로 다르다.
        private List<Participant> participantsOf(int count) {
            return LongStream.rangeClosed(1, count)
                    .mapToObj(ParticipantFixture.LEE::createWithId)
                    .toList();
        }

        private VerifyGatheringJoinableQuery query(String consentVersion) {
            return query(true, consentVersion);
        }

        private VerifyGatheringJoinableQuery query(boolean consentAgreed, String consentVersion) {
            return new VerifyGatheringJoinableQuery(
                    JOIN_TOKEN,
                    GOOGLE_SUBJECT,
                    HYPHENATED_PHONE_NUMBER,
                    consentAgreed,
                    consentVersion);
        }

        private void givenJoinableGathering(List<Participant> participants) {
            givenGathering(
                    GatheringFixture.FRIDAY_DINNER.createWithIdAndOpenedAt(
                            GATHERING_ID, OPEN_PERIOD_OPENED_AT, participants));
        }

        private void givenGathering(Gathering gathering) {
            given(gatheringJoinTokenRepository.findGatheringIdByValue(JOIN_TOKEN))
                    .willReturn(Optional.of(GATHERING_ID));
            givenParticipantCount(gathering.getParticipants().size());
            givenRetention(GatheringRetentionFixture.RETAINED);
            given(gatheringRepository.findById(GATHERING_ID)).willReturn(Optional.of(gathering));
        }
    }

    private void givenParticipantCount(int count) {
        given(gatheringRepository.countParticipants(GATHERING_ID)).willReturn(count);
    }

    private void givenRetention(GatheringRetentionFixture retention) {
        given(gatheringRetentionRepository.findByGatheringId(GATHERING_ID))
                .willReturn(Optional.of(retention.create(GATHERING_ID, NOW)));
    }
}
