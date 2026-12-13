package com.symphonia.member.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.symphonia.IntegrationTest;
import com.symphonia.auth.domain.repository.BlacklistAccessTokenRepository;
import com.symphonia.auth.domain.repository.RefreshTokenRepository;
import com.symphonia.auth.helper.AuthHelper;
import com.symphonia.common.exception.error.CommonErrorCode;
import com.symphonia.gathering.fixture.GatheringFixture;
import com.symphonia.gathering.helper.GatheringHelper;
import com.symphonia.member.application.event.MemberDeletedEvent;
import com.symphonia.member.domain.entity.Member;
import com.symphonia.member.domain.entity.Role;
import com.symphonia.member.domain.policy.MemberPolicy;
import com.symphonia.member.fixture.MemberFixture;
import com.symphonia.member.helper.MemberHelper;
import com.symphonia.member.presentation.dto.request.UpdateMemberRequest;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.transaction.TestTransaction;

@RecordApplicationEvents
class MemberControllerTest extends IntegrationTest {

    @Autowired private MemberHelper memberHelper;
    @Autowired private GatheringHelper gatheringHelper;
    @Autowired private AuthHelper authHelper;
    @Autowired private ApplicationEvents applicationEvents;
    @Autowired private BlacklistAccessTokenRepository blacklistAccessTokenRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Nested
    @DisplayName("GET /api/v1/members/consent는")
    class GetConsentVersion {

        @Test
        @DisplayName("인증 없이 현재 약관 버전을 반환한다")
        void shouldReturnConsentVersionWhenUnauthenticated() throws Exception {
            // when & then
            mockMvc.perform(get("/api/v1/members/consent"))
                    .andExpect(status().isOk())
                    .andExpect(
                            jsonPath("$.data.consentVersion").value(MemberPolicy.CONSENT_VERSION));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/members/me는")
    class Get {

        @Nested
        @DisplayName("인증된 요청인 경우")
        class WhenAuthenticated {

            @Test
            @DisplayName("멤버 정보를 반환한다")
            void shouldReturnMember() throws Exception {
                // given
                MemberSession memberSession = authenticateMember();

                // when & then
                mockMvc.perform(
                                get("/api/v1/members/me")
                                        .header(HttpHeaders.AUTHORIZATION, memberSession.token()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.id").value(memberSession.member().getId()))
                        .andExpect(
                                jsonPath("$.data.nickname")
                                        .value(memberSession.member().getNickname()));
            }
        }

        @Nested
        @DisplayName("인증 토큰이 없는 경우")
        class WhenUnauthenticated {

            @Test
            @DisplayName("401과 Bearer 인증을 요구하는 WWW-Authenticate 헤더를 반환한다")
            void shouldReturnUnauthorizedWithBearerChallenge() throws Exception {
                // when & then
                mockMvc.perform(get("/api/v1/members/me"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(
                                header().string(
                                                HttpHeaders.WWW_AUTHENTICATE,
                                                "Bearer realm=\"symphonia\""));
            }
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/members/me는")
    class Update {

        @Test
        @DisplayName("닉네임을 수정한다")
        void shouldUpdateNickname() throws Exception {
            // given
            String token = authenticateMember().token();
            UpdateMemberRequest request = new UpdateMemberRequest("새로운 닉네임");

            // when & then
            mockMvc.perform(
                            patch("/api/v1/members/me")
                                    .header(HttpHeaders.AUTHORIZATION, token)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.nickname").value("새로운 닉네임"));
        }

        @Nested
        @DisplayName("인증 토큰이 없는 경우")
        class WhenUnauthenticated {

            @Test
            @DisplayName("401을 반환한다")
            void shouldReturnUnauthorized() throws Exception {
                // given
                UpdateMemberRequest request = new UpdateMemberRequest("새로운 닉네임");

                // when & then
                mockMvc.perform(
                                patch("/api/v1/members/me")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isUnauthorized());
            }
        }

        @Nested
        @DisplayName("닉네임이 최대 길이와 같은 경우")
        class WhenNicknameHasMaxLength {

            @Test
            @DisplayName("200을 반환한다")
            void shouldReturnOk() throws Exception {
                // given
                String token = authenticateMember().token();
                UpdateMemberRequest request = new UpdateMemberRequest("가".repeat(20));

                // when & then
                mockMvc.perform(
                                patch("/api/v1/members/me")
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isOk());
            }
        }

        @Nested
        @DisplayName("닉네임이 최대 길이를 1자 넘는 경우")
        class WhenNicknameTooLong {

            @Test
            @DisplayName("400을 반환한다")
            void shouldReturnBadRequest() throws Exception {
                // given
                String token = authenticateMember().token();
                UpdateMemberRequest request = new UpdateMemberRequest("가".repeat(21));

                // when & then
                mockMvc.perform(
                                patch("/api/v1/members/me")
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                jsonPath("$.data.code")
                                        .value(CommonErrorCode.METHOD_ARGUMENT_NOT_VALID.getCode()))
                        .andExpect(jsonPath("$.data.violations[0].field").value("nickname"));
            }
        }

        @Nested
        @DisplayName("닉네임이 빈 값인 경우")
        class WhenNicknameBlank {

            @Test
            @DisplayName("400을 반환한다")
            void shouldReturnBadRequest() throws Exception {
                // given
                String token = authenticateMember().token();
                UpdateMemberRequest request = new UpdateMemberRequest("");

                // when & then
                mockMvc.perform(
                                patch("/api/v1/members/me")
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.ok").value(false))
                        .andExpect(
                                jsonPath("$.data.code")
                                        .value(CommonErrorCode.METHOD_ARGUMENT_NOT_VALID.getCode()))
                        .andExpect(jsonPath("$.data.violations[0].field").value("nickname"));
            }
        }
    }

    @Nested
    @DisplayName("GET /api/v1/members/me/withdrawal-check는")
    class CheckWithdrawal {

        @Nested
        @DisplayName("모임장으로 연 모임이 없는 경우")
        class WhenNoGatherings {

            @Test
            @DisplayName("진행 중인 모임 수 0과 파기 예정 시각 없이 200을 반환한다")
            void shouldReturnZeroOngoingGatherings() throws Exception {
                // given
                MemberSession memberSession = authenticateMember();

                // when & then
                mockMvc.perform(
                                get("/api/v1/members/me/withdrawal-check")
                                        .header(HttpHeaders.AUTHORIZATION, memberSession.token()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.ongoingGatheringCount").value(0))
                        .andExpect(jsonPath("$.data.lastGatheringDeletesAt").doesNotExist());
            }
        }

        @Nested
        @DisplayName("모임장으로 연 모임이 있는 경우")
        class WhenHostingGatherings {

            @Test
            @DisplayName("파기 시각이 지나지 않은 내 모임만 세고 가장 늦은 파기 예정 시각과 함께 200을 반환한다")
            void shouldCountOnlyOngoingGatheringsOfMember() throws Exception {
                // given
                MemberSession memberSession = authenticateMember();
                Long memberId = memberSession.member().getId();
                Member otherMember = memberHelper.save(MemberFixture.GOOGLE);
                gatheringHelper.save(GatheringFixture.FRIDAY_DINNER, memberId);
                gatheringHelper.save(GatheringFixture.FRIDAY_DINNER, memberId);
                gatheringHelper.save(
                        GatheringFixture.FRIDAY_DINNER,
                        memberId,
                        LocalDateTime.now().minusDays(30));
                gatheringHelper.save(GatheringFixture.FRIDAY_DINNER, otherMember.getId());

                // when & then
                mockMvc.perform(
                                get("/api/v1/members/me/withdrawal-check")
                                        .header(HttpHeaders.AUTHORIZATION, memberSession.token()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.ongoingGatheringCount").value(2))
                        .andExpect(jsonPath("$.data.lastGatheringDeletesAt").isNotEmpty());
            }
        }

        @Nested
        @DisplayName("인증 토큰이 없는 경우")
        class WhenUnauthenticated {

            @Test
            @DisplayName("401을 반환한다")
            void shouldReturnUnauthorized() throws Exception {
                // when & then
                mockMvc.perform(get("/api/v1/members/me/withdrawal-check"))
                        .andExpect(status().isUnauthorized());
            }
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/members/me는")
    class Delete {

        @Test
        @DisplayName("멤버를 삭제하고 MemberDeletedEvent를 발행한다")
        void shouldDeleteMemberAndPublishMemberDeletedEvent() throws Exception {
            // given
            Member member = memberHelper.save(MemberFixture.KAKAO);
            String accessToken =
                    authHelper.generateAccessToken(
                            String.valueOf(member.getId()), member.getRole().name());

            // when & then
            mockMvc.perform(
                            delete("/api/v1/members/me")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authHelper.bearerHeader(accessToken)))
                    .andExpect(status().isNoContent());
            assertThat(applicationEvents.stream(MemberDeletedEvent.class))
                    .anySatisfy(
                            event -> {
                                assertThat(event.memberId()).isEqualTo(member.getId());
                                assertThat(event.accessToken()).isEqualTo(accessToken);
                            });
        }

        @Test
        @DisplayName("멤버 삭제가 커밋되면 액세스 토큰을 블랙리스트에 등록하고 리프레시 토큰을 삭제한다")
        void shouldBlacklistAccessTokenAndDeleteRefreshTokenWhenCommitted() throws Exception {
            // given
            Member member = memberHelper.save(MemberFixture.KAKAO);
            String accessToken =
                    authHelper.generateAccessToken(
                            String.valueOf(member.getId()), member.getRole().name());
            String refreshToken = authHelper.issueRefreshTokenFor(member);

            // when
            mockMvc.perform(
                            delete("/api/v1/members/me")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authHelper.bearerHeader(accessToken)))
                    .andExpect(status().isNoContent());
            TestTransaction.flagForCommit();
            TestTransaction.end();

            // then
            assertThat(blacklistAccessTokenRepository.isBlacklisted(accessToken)).isTrue();
            assertThat(refreshTokenRepository.findMemberIdByValue(refreshToken)).isEmpty();
        }

        @Test
        @DisplayName("멤버 삭제가 커밋되면 다른 기기에서 발급한 액세스 토큰으로도 인증되지 않는다")
        void shouldRejectAccessTokenOfOtherDeviceWhenCommitted() throws Exception {
            // given
            Member member = memberHelper.save(MemberFixture.KAKAO);
            String requestAccessToken =
                    authHelper.generateAccessToken(
                            String.valueOf(member.getId()), member.getRole().name());
            // 같은 초에 같은 클레임으로 발급하면 요청한 토큰과 값이 같아져 블랙리스트에 걸리므로 권한을 달리한다.
            String otherDeviceAccessToken =
                    authHelper.generateAccessToken(
                            String.valueOf(member.getId()), Role.ROLE_ADMIN.name());

            // when
            mockMvc.perform(
                            delete("/api/v1/members/me")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authHelper.bearerHeader(requestAccessToken)))
                    .andExpect(status().isNoContent());
            TestTransaction.flagForCommit();
            TestTransaction.end();

            // then
            mockMvc.perform(
                            get("/api/v1/members/me")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authHelper.bearerHeader(otherDeviceAccessToken)))
                    .andExpect(status().isUnauthorized());
            assertThat(blacklistAccessTokenRepository.isBlacklisted(otherDeviceAccessToken))
                    .isFalse();
        }

        @Nested
        @DisplayName("인증 토큰이 없는 경우")
        class WhenUnauthenticated {

            @Test
            @DisplayName("401을 반환한다")
            void shouldReturnUnauthorized() throws Exception {
                // when & then
                mockMvc.perform(delete("/api/v1/members/me")).andExpect(status().isUnauthorized());
            }
        }
    }

    private MemberSession authenticateMember() {
        Member member = memberHelper.save(MemberFixture.KAKAO);
        String token = authHelper.bearerTokenFor(member);
        return new MemberSession(member, token);
    }

    private record MemberSession(Member member, String token) {}
}
