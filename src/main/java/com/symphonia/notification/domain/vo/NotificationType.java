package com.symphonia.notification.domain.vo;

import java.time.Duration;
import java.util.Optional;

// 모임장에게 보내는 알림의 종류다. 알림에는 모임 이름과 아래 문구만 담고, 참여자 이름과 금액은 담지 않는다.
// 송금 알림은 참여자가 알린 사실만 전하므로 입금이 확정된 것처럼 쓰지 않는다.
// 기록 기간은 한 번만 연장할 수 있으므로, 이미 연장한 모임에는 연장을 안내하지 않는 extended 본문을 보낸다.
// 정산 건이 있는 모임에는 빠진 차수를 확인하라는 recorded 본문을 보낸다. recorded 본문은 그런 모임에 보내는 마감 임박 알림만 가진다.
// channelId는 앱의 Android 알림 채널 id다.
// 태그가 같은 알림은 기기에서 하나로 갱신된다. 마감 24시간 전과 12시간 전 알림은 같은 태그를 쓴다.
// timeToLive는 기기에 닿지 않은 알림을 FCM이 보관하는 시간이다.
// 마감 임박 알림은 늦게 도착하면 쓸모가 없어 12시간으로 제한하고, 송금 알림은 null이라 FCM의 기본값을 따른다.
public enum NotificationType {
    SHARES_SENT("shares-sent", "송금했다고 알렸어요. 확인해 주세요", null, null, null, null),
    RECORDING_CLOSES_IN_24_HOURS(
            "recording-closing",
            "정산을 기록하거나 기간을 연장해 주세요",
            "정산을 기록해 주세요",
            null,
            null,
            Duration.ofHours(12)),
    RECORDING_CLOSES_IN_12_HOURS(
            "recording-closing",
            "정산을 기록하거나 기간을 연장해 주세요",
            "정산을 기록해 주세요",
            "빠진 차수가 있는지 확인하고, 필요하면 기간을 연장해 주세요",
            "빠진 차수가 있는지 확인해 주세요",
            Duration.ofHours(12));

    private final String channelId;
    private final String body;
    private final String extendedBody;
    private final String recordedBody;
    private final String recordedExtendedBody;
    private final Duration timeToLive;

    NotificationType(
            String channelId,
            String body,
            String extendedBody,
            String recordedBody,
            String recordedExtendedBody,
            Duration timeToLive) {
        this.channelId = channelId;
        this.body = body;
        this.extendedBody = extendedBody;
        this.recordedBody = recordedBody;
        this.recordedExtendedBody = recordedExtendedBody;
        this.timeToLive = timeToLive;
    }

    public Optional<Duration> getTimeToLive() {
        return Optional.ofNullable(timeToLive);
    }

    public String tagOf(Long gatheringId) {
        return channelId + ":" + gatheringId;
    }

    public String bodyOf(boolean recordingExtended, boolean settlementRecorded) {
        String unrecorded =
                Optional.ofNullable(extendedBody).filter(_ -> recordingExtended).orElse(body);

        return Optional.ofNullable(recordingExtended ? recordedExtendedBody : recordedBody)
                .filter(_ -> settlementRecorded)
                .orElse(unrecorded);
    }

    public String getChannelId() {
        return channelId;
    }
}
