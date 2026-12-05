package com.symphonia.notification.domain.vo;

// 모임장에게 보내는 알림의 종류다. 알림에는 모임 이름과 아래 문구만 담고, 참여자 이름과 금액은 담지 않는다.
// 송금 알림은 참여자가 알린 사실만 전하므로 입금이 확정된 것처럼 쓰지 않는다.
// 태그가 같은 알림은 기기에서 하나로 갱신된다. 마감 24시간 전과 12시간 전 알림은 같은 태그를 쓴다.
public enum NotificationType {
    SHARES_SENT("shares-sent", "송금했다고 알렸어요. 확인해 주세요"),
    RECORDING_CLOSES_IN_24_HOURS("recording-closing", "정산을 기록하거나 기간을 연장해 주세요"),
    RECORDING_CLOSES_IN_12_HOURS("recording-closing", "정산을 기록하거나 기간을 연장해 주세요");

    private final String tagPrefix;
    private final String body;

    NotificationType(String tagPrefix, String body) {
        this.tagPrefix = tagPrefix;
        this.body = body;
    }

    public String tagOf(Long gatheringId) {
        return tagPrefix + ":" + gatheringId;
    }

    public String getBody() {
        return body;
    }
}
