package com.symphonia.notification.infrastructure.fcm.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.symphonia.UnitTest;
import com.symphonia.notification.domain.vo.NotificationType;
import com.symphonia.notification.domain.vo.PushMessage;
import com.symphonia.notification.domain.vo.PushResult;
import com.symphonia.notification.infrastructure.fcm.config.FcmConfig;
import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayName("FcmPushClient 단위 테스트")
class FcmPushClientTest extends UnitTest {

    private static final String SEND_URI = "https://fcm.test/v1/projects/test/messages:send";
    private static final String DEVICE_TOKEN = "device-token";
    private static final PushMessage MESSAGE =
            new PushMessage(NotificationType.SHARES_SENT, 10L, "금요일 저녁", false, false);
    private static final GoogleCredentials CREDENTIALS =
            GoogleCredentials.create(new AccessToken("access-token", null));
    private static final Duration TOKEN_TIMEOUT = Duration.ofSeconds(1);

    // 응답 없는 인증 갱신을 흉내 낸 스레드는 테스트가 끝나면 풀어 준다.
    private final CountDownLatch refreshReleased = new CountDownLatch(1);

    private MockRestServiceServer mockServer;
    private RestClient restClient;
    private FcmPushClient fcmPushClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        restClient = builder.build();
        fcmPushClient = new FcmPushClient(restClient, CREDENTIALS, SEND_URI, TOKEN_TIMEOUT);
    }

    @AfterEach
    void tearDown() {
        refreshReleased.countDown();
    }

    @Nested
    @DisplayName("send 메서드는")
    class Send {

        @Test
        @DisplayName("모임 이름과 문구, 알림 종류와 모임 id, 태그와 채널을 담아 보낸다")
        void shouldSendMessageWithDataTagAndChannel() {
            // given
            mockServer
                    .expect(requestTo(SEND_URI))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer access-token"))
                    .andExpect(jsonPath("$.message.android.ttl").doesNotExist())
                    .andExpect(
                            content()
                                    .json(
                                            """
                                            {"message":{
                                              "token":"device-token",
                                              "notification":{"title":"금요일 저녁",
                                                "body":"송금했다고 알렸어요. 확인해 주세요"},
                                              "data":{"type":"SHARES_SENT","gatheringId":"10"},
                                              "android":{"notification":{
                                                "tag":"shares-sent:10","channelId":"shares-sent"}}}}
                                            """))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

            // when
            PushResult result = fcmPushClient.send(DEVICE_TOKEN, MESSAGE);

            // then
            assertThat(result).isEqualTo(PushResult.DELIVERED);
            mockServer.verify();
        }

        @Test
        @DisplayName("마감 임박 알림은 연장을 안내하는 문구와 12시간의 유효 시간으로 보낸다")
        void shouldSuggestExtensionWithTimeToLiveWhenNotExtended() {
            // given
            mockServer
                    .expect(requestTo(SEND_URI))
                    .andExpect(jsonPath("$.message.android.ttl").value("43200s"))
                    .andExpect(
                            jsonPath("$.message.notification.body").value("정산을 기록하거나 기간을 연장해 주세요"))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
            PushMessage reminder =
                    new PushMessage(
                            NotificationType.RECORDING_CLOSES_IN_24_HOURS,
                            10L,
                            "금요일 저녁",
                            false,
                            false);

            // when
            fcmPushClient.send(DEVICE_TOKEN, reminder);

            // then
            mockServer.verify();
        }

        @Test
        @DisplayName("이미 연장한 모임의 마감 임박 알림에는 연장을 안내하지 않는다")
        void shouldNotSuggestExtensionWhenAlreadyExtended() {
            // given
            mockServer
                    .expect(requestTo(SEND_URI))
                    .andExpect(jsonPath("$.message.notification.body").value("정산을 기록해 주세요"))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
            PushMessage reminder =
                    new PushMessage(
                            NotificationType.RECORDING_CLOSES_IN_12_HOURS,
                            10L,
                            "금요일 저녁",
                            true,
                            false);

            // when
            fcmPushClient.send(DEVICE_TOKEN, reminder);

            // then
            mockServer.verify();
        }

        @Test
        @DisplayName("정산 건이 있는 모임에는 빠진 차수 확인과 연장을 안내한다")
        void shouldAskToCheckRoundsAndSuggestExtensionWhenSettlementRecorded() {
            // given
            mockServer
                    .expect(requestTo(SEND_URI))
                    .andExpect(
                            jsonPath("$.message.notification.body")
                                    .value("빠진 차수가 있는지 확인하고, 필요하면 기간을 연장해 주세요"))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
            PushMessage reminder =
                    new PushMessage(
                            NotificationType.RECORDING_CLOSES_IN_12_HOURS,
                            10L,
                            "금요일 저녁",
                            false,
                            true);

            // when
            fcmPushClient.send(DEVICE_TOKEN, reminder);

            // then
            mockServer.verify();
        }

        @Test
        @DisplayName("정산 건이 있는 연장한 모임에는 빠진 차수 확인만 안내한다")
        void shouldOnlyAskToCheckRoundsWhenSettlementRecordedAndExtended() {
            // given
            mockServer
                    .expect(requestTo(SEND_URI))
                    .andExpect(jsonPath("$.message.notification.body").value("빠진 차수가 있는지 확인해 주세요"))
                    .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
            PushMessage reminder =
                    new PushMessage(
                            NotificationType.RECORDING_CLOSES_IN_12_HOURS,
                            10L,
                            "금요일 저녁",
                            true,
                            true);

            // when
            fcmPushClient.send(DEVICE_TOKEN, reminder);

            // then
            mockServer.verify();
        }

        @Test
        @DisplayName("FCM이 UNREGISTERED라고 응답하면 만료된 토큰으로 알린다")
        void shouldReturnTokenExpiredWhenUnregistered() {
            // given
            mockServer
                    .expect(requestTo(SEND_URI))
                    .andRespond(
                            withStatus(HttpStatus.NOT_FOUND)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .body(
                                            """
                                            {"error":{"details":[{"errorCode":"UNREGISTERED"}]}}
                                            """));

            // when
            PushResult result = fcmPushClient.send(DEVICE_TOKEN, MESSAGE);

            // then
            assertThat(result).isEqualTo(PushResult.TOKEN_EXPIRED);
        }

        @Test
        @DisplayName("UNREGISTERED가 아닌 404는 토큰을 만료로 보지 않고 실패로 알린다")
        void shouldReturnFailedWhenNotFoundWithoutUnregistered() {
            // given
            mockServer.expect(requestTo(SEND_URI)).andRespond(withStatus(HttpStatus.NOT_FOUND));

            // when
            PushResult result = fcmPushClient.send(DEVICE_TOKEN, MESSAGE);

            // then
            assertThat(result).isEqualTo(PushResult.FAILED);
        }

        @Test
        @DisplayName("FCM이 오류로 응답하면 실패로 알린다")
        void shouldReturnFailedWhenServerError() {
            // given
            mockServer.expect(requestTo(SEND_URI)).andRespond(withServerError());

            // when
            PushResult result = fcmPushClient.send(DEVICE_TOKEN, MESSAGE);

            // then
            assertThat(result).isEqualTo(PushResult.FAILED);
        }

        @Test
        @DisplayName("인증 토큰 갱신이 정한 시간 안에 끝나지 않으면 기다리지 않고 실패로 알린다")
        void shouldReturnFailedWhenTokenRefreshTimesOut() {
            // given
            CountDownLatch finished = new CountDownLatch(1);
            FcmPushClient client =
                    new FcmPushClient(
                            restClient,
                            hangingCredentials(finished),
                            SEND_URI,
                            Duration.ofMillis(100));

            // when
            PushResult result = client.send(DEVICE_TOKEN, MESSAGE);

            // then
            assertThat(result).isEqualTo(PushResult.FAILED);
            assertThat(finished.getCount()).isEqualTo(1);
        }

        // 실제 요청 팩토리가 던지는 예외로 판정해야 하므로 로컬 소켓을 열어 확인한다.
        @Nested
        @DisplayName("네트워크 오류가 나는 경우")
        class WhenNetworkFails {

            @Test
            @DisplayName("연결하지 못하면 실패로 알린다")
            void shouldReturnFailedWhenConnectionRefused() throws IOException {
                // given
                int closedPort;
                try (ServerSocket socket = new ServerSocket(0)) {
                    closedPort = socket.getLocalPort();
                }
                FcmPushClient client = clientFor(closedPort);

                // when
                PushResult result = client.send(DEVICE_TOKEN, MESSAGE);

                // then
                assertThat(result).isEqualTo(PushResult.FAILED);
            }

            @Test
            @DisplayName("보낸 뒤 응답을 받지 못하면 알 수 없음으로 알린다")
            void shouldReturnUnknownWhenResponseTimesOut() throws IOException {
                // given
                try (ServerSocket silentServer = new ServerSocket(0)) {
                    FcmPushClient client = clientFor(silentServer.getLocalPort());

                    // when
                    PushResult result = client.send(DEVICE_TOKEN, MESSAGE);

                    // then
                    assertThat(result).isEqualTo(PushResult.UNKNOWN);
                }
            }

            private FcmPushClient clientFor(int port) {
                return new FcmPushClient(
                        FcmConfig.fcmRestClient(Duration.ofSeconds(1), Duration.ofMillis(300)),
                        CREDENTIALS,
                        "http://localhost:" + port + "/messages:send",
                        TOKEN_TIMEOUT);
            }
        }

        private GoogleCredentials hangingCredentials(CountDownLatch finished) {
            return new GoogleCredentials() {
                @Override
                public AccessToken refreshAccessToken() throws IOException {
                    try {
                        refreshReleased.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    finished.countDown();
                    throw new IOException("갱신 중단");
                }
            };
        }
    }
}
