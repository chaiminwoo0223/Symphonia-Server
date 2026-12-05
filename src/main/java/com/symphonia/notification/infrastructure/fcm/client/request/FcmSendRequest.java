package com.symphonia.notification.infrastructure.fcm.client.request;

import com.symphonia.notification.domain.vo.PushMessage;
import java.util.Map;

// FCM HTTP v1 API의 messages:send 요청이다. data는 앱이 눌렀을 때 이동할 화면을 정하는 데 쓴다.
public record FcmSendRequest(Message message) {
    public static FcmSendRequest of(String deviceToken, PushMessage pushMessage) {
        return new FcmSendRequest(
                new Message(
                        deviceToken,
                        new Notification(pushMessage.gatheringName(), pushMessage.type().getBody()),
                        Map.of(
                                "type", pushMessage.type().name(),
                                "gatheringId", String.valueOf(pushMessage.gatheringId())),
                        new Android(
                                new AndroidNotification(
                                        pushMessage.type().tagOf(pushMessage.gatheringId()),
                                        pushMessage.type().getChannelId()))));
    }

    public record Message(
            String token, Notification notification, Map<String, String> data, Android android) {}

    public record Notification(String title, String body) {}

    public record Android(AndroidNotification notification) {}

    public record AndroidNotification(String tag, String channelId) {}
}
