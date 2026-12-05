package com.symphonia.notification.infrastructure.fcm.client;

import com.google.auth.oauth2.GoogleCredentials;
import com.symphonia.notification.domain.client.PushClient;
import com.symphonia.notification.domain.vo.PushMessage;
import com.symphonia.notification.domain.vo.PushResult;
import com.symphonia.notification.infrastructure.fcm.client.request.FcmSendRequest;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpConnectTimeoutException;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

// FCM HTTP v1 API로 보낸다. 요청이 FCM에 닿지 않았거나 FCM이 거절하면 실패이고, 보낸 뒤 응답을 받지 못하면 알 수 없음이다.
// 로그에는 기기 토큰, 모임 이름, 응답 본문을 남기지 않는다.
@Slf4j
@RequiredArgsConstructor
public class FcmPushClient implements PushClient {
    private static final String UNREGISTERED = "\"UNREGISTERED\"";

    private final RestClient restClient;
    private final GoogleCredentials credentials;
    private final String sendUri;

    @Override
    public PushResult send(String deviceToken, PushMessage message) {
        try {
            credentials.refreshIfExpired();
        } catch (IOException e) {
            return log(message, PushResult.FAILED, e.getClass().getSimpleName());
        }

        try {
            restClient
                    .post()
                    .uri(sendUri)
                    .headers(
                            headers ->
                                    headers.setBearerAuth(
                                            credentials.getAccessToken().getTokenValue()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(FcmSendRequest.of(deviceToken, message))
                    .retrieve()
                    .toBodilessEntity();

            return PushResult.DELIVERED;
        } catch (RestClientResponseException e) {
            return log(message, toRejection(e), e.getStatusCode().toString());
        } catch (ResourceAccessException e) {
            return log(message, toNetworkFailure(e), e.getClass().getSimpleName());
        } catch (RestClientException e) {
            return log(message, PushResult.UNKNOWN, e.getClass().getSimpleName());
        }
    }

    private PushResult log(PushMessage message, PushResult result, String reason) {
        log.warn(
                "[Notification] gatheringId={} type={} result={} reason={}",
                message.gatheringId(),
                message.type(),
                result,
                reason);

        return result;
    }

    // 404는 프로젝트 설정이 틀려도 나오므로, FCM이 UNREGISTERED라고 알린 경우에만 만료된 토큰으로 본다.
    private PushResult toRejection(RestClientResponseException e) {
        return e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)
                        && e.getResponseBodyAsString().contains(UNREGISTERED)
                ? PushResult.TOKEN_EXPIRED
                : PushResult.FAILED;
    }

    private PushResult toNetworkFailure(ResourceAccessException e) {
        return Stream.<Throwable>iterate(e.getCause(), Objects::nonNull, Throwable::getCause)
                        .anyMatch(
                                cause ->
                                        cause instanceof ConnectException
                                                || cause instanceof HttpConnectTimeoutException)
                ? PushResult.FAILED
                : PushResult.UNKNOWN;
    }
}
