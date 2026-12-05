package com.symphonia.notification.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.symphonia.IntegrationTest;
import com.symphonia.auth.helper.AuthHelper;
import com.symphonia.auth.presentation.dto.request.LogoutRequest;
import com.symphonia.member.domain.entity.Member;
import com.symphonia.member.fixture.MemberFixture;
import com.symphonia.member.helper.MemberHelper;
import com.symphonia.notification.presentation.dto.request.RegisterDeviceTokenRequest;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DisplayName("DeviceTokenController 통합 테스트")
class DeviceTokenControllerTest extends IntegrationTest {

    private static final String DEVICE_TOKEN = "device-token";

    @Autowired private MemberHelper memberHelper;
    @Autowired private AuthHelper authHelper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Nested
    @DisplayName("PUT /api/v1/device-tokens는")
    class Register {

        @Test
        @DisplayName("로그인한 회원의 기기 토큰을 저장하고 204를 반환한다")
        void shouldSaveDeviceTokenOfMember() throws Exception {
            // given
            Member member = memberHelper.save(MemberFixture.KAKAO);

            // when & then
            mockMvc.perform(
                            put("/api/v1/device-tokens")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authHelper.bearerTokenFor(member))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    new RegisterDeviceTokenRequest(DEVICE_TOKEN))))
                    .andExpect(status().isNoContent());
            assertThat(findMemberIds()).containsExactly(member.getId());
        }

        @Test
        @DisplayName("토큰이 비어 있으면 400을 반환한다")
        void shouldReturnBadRequestWhenDeviceTokenIsBlank() throws Exception {
            // given
            Member member = memberHelper.save(MemberFixture.KAKAO);

            // when & then
            mockMvc.perform(
                            put("/api/v1/device-tokens")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authHelper.bearerTokenFor(member))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    new RegisterDeviceTokenRequest(" "))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.data.code").value("METHOD_ARGUMENT_NOT_VALID"));
        }

        @Test
        @DisplayName("인증하지 않으면 401을 반환한다")
        void shouldReturnUnauthorizedWhenUnauthenticated() throws Exception {
            // when & then
            mockMvc.perform(
                            put("/api/v1/device-tokens")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    new RegisterDeviceTokenRequest(DEVICE_TOKEN))))
                    .andExpect(status().isUnauthorized());
        }
    }

    // 삭제는 커밋 직전 리스너가 하므로 트랜잭션 롤백 없이 실제로 커밋해서 확인한다.
    @Nested
    @DisplayName("등록한 기기 토큰은")
    class Delete {

        @AfterEach
        void deleteCommittedRows() {
            jdbcTemplate.update("DELETE FROM device_token");
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        @DisplayName("로그아웃 요청에 담으면 지워진다")
        void shouldBeDeletedWhenSentOnLogout() throws Exception {
            // given
            insertDeviceToken(1L);

            // when
            mockMvc.perform(
                            post("/api/v1/auth/logout")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    new LogoutRequest(null, DEVICE_TOKEN))))
                    .andExpect(status().isNoContent());

            // then
            assertThat(findMemberIds()).isEmpty();
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        @DisplayName("회원이 탈퇴하면 지워진다")
        void shouldBeDeletedWhenMemberWithdraws() throws Exception {
            // given
            Member member = memberHelper.save(MemberFixture.KAKAO);
            insertDeviceToken(member.getId());

            // when
            mockMvc.perform(
                            delete("/api/v1/members/me")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            authHelper.bearerTokenFor(member)))
                    .andExpect(status().isNoContent());

            // then
            assertThat(findMemberIds()).isEmpty();
        }
    }

    private void insertDeviceToken(Long memberId) {
        jdbcTemplate.update(
                "INSERT INTO device_token (token, member_id) VALUES (?, ?)",
                DEVICE_TOKEN,
                memberId);
    }

    private List<Long> findMemberIds() {
        return jdbcTemplate.queryForList(
                "SELECT member_id FROM device_token WHERE token = ?", Long.class, DEVICE_TOKEN);
    }
}
