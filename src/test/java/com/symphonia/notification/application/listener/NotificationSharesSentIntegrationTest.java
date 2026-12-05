package com.symphonia.notification.application.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.verify;

import com.symphonia.IntegrationTest;
import com.symphonia.gathering.application.event.SharesSentEvent;
import com.symphonia.notification.domain.client.PushClient;
import com.symphonia.notification.domain.vo.PushResult;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

class NotificationSharesSentIntegrationTest extends IntegrationTest {

    private static final Long HOST_MEMBER_ID = 1L;
    private static final String DEVICE_TOKEN = "device-token";

    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private PushClient pushClient;

    @BeforeEach
    void insertDeviceToken() {
        jdbcTemplate.update(
                "INSERT INTO device_token (token, member_id) VALUES (?, ?)",
                DEVICE_TOKEN,
                HOST_MEMBER_ID);
    }

    @AfterEach
    void deleteDeviceToken() {
        jdbcTemplate.update("DELETE FROM device_token");
    }

    @Nested
    @DisplayName("handle 메서드는 보냄 이벤트가 커밋되면")
    class Handle {

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        @DisplayName("모임장이 결제자면 알림 전용 스레드에서 보낸다")
        void shouldSendOnNotificationThreadWhenPaidToHost() {
            // given
            CompletableFuture<String> sendingThread = new CompletableFuture<>();
            willAnswer(
                            _ -> {
                                sendingThread.complete(Thread.currentThread().getName());

                                return PushResult.DELIVERED;
                            })
                    .given(pushClient)
                    .send(eq(DEVICE_TOKEN), any());

            // when
            publishCommitted(new SharesSentEvent(10L, "금요일 저녁", HOST_MEMBER_ID, true));

            // then
            assertThat(sendingThread)
                    .succeedsWithin(Duration.ofSeconds(5), InstanceOfAssertFactories.STRING)
                    .startsWith("notification-");
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        @DisplayName("모임장이 결제자가 아니면 보내지 않는다")
        void shouldNotSendWhenNotPaidToHost() {
            // when
            publishCommitted(new SharesSentEvent(10L, "금요일 저녁", HOST_MEMBER_ID, false));

            // then
            verify(pushClient, after(500).never()).send(any(), any());
        }
    }

    private void publishCommitted(SharesSentEvent event) {
        transactionTemplate.executeWithoutResult(_ -> eventPublisher.publishEvent(event));
    }
}
