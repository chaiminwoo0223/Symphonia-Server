package com.symphonia.notification.infrastructure.fcm.config;

import com.google.auth.oauth2.ServiceAccountCredentials;
import com.symphonia.notification.domain.client.PushClient;
import com.symphonia.notification.domain.exception.FcmCredentialsLoadFailedException;
import com.symphonia.notification.infrastructure.fcm.client.FcmPushClient;
import com.symphonia.notification.infrastructure.fcm.config.properties.FcmProperties;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

// 공용 RestClient를 쓰지 않는 이유는 연결 타임아웃을 응답 타임아웃과 다른 예외로 받아야 하기 때문이다.
// 연결하지 못한 발송은 다시 보내고, 응답을 받지 못한 발송은 다시 보내지 않는다.
// 키가 없거나 읽지 못하면 알림이 조용히 사라지지 않도록 기동에 실패한다.
@Configuration
@ConditionalOnProperty(name = "notification.fcm.enabled", havingValue = "true")
@EnableConfigurationProperties(FcmProperties.class)
public class FcmConfig {
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final String SEND_URI =
            "https://fcm.googleapis.com/v1/projects/%s/messages:send";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration TOKEN_TIMEOUT = Duration.ofSeconds(5);

    public static RestClient fcmRestClient(Duration connectTimeout, Duration readTimeout) {
        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        requestFactory.setReadTimeout(readTimeout);

        return RestClient.builder().requestFactory(requestFactory).build();
    }

    @Bean
    public PushClient fcmPushClient(FcmProperties properties) {
        ServiceAccountCredentials credentials = load(properties.serviceAccount());

        return new FcmPushClient(
                fcmRestClient(CONNECT_TIMEOUT, READ_TIMEOUT),
                credentials.createScoped(SCOPE),
                SEND_URI.formatted(credentials.getProjectId()),
                TOKEN_TIMEOUT);
    }

    private ServiceAccountCredentials load(String serviceAccount) {
        try {
            return ServiceAccountCredentials.fromStream(
                    new ByteArrayInputStream(Base64.getMimeDecoder().decode(serviceAccount)));
        } catch (IOException | IllegalArgumentException e) {
            throw new FcmCredentialsLoadFailedException();
        }
    }
}
