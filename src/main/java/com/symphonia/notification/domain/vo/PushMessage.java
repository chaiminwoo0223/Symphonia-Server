package com.symphonia.notification.domain.vo;

// 기기 하나에 보낼 알림이다. 앱은 알림 종류와 모임 id로 눌렀을 때 이동할 화면을 정한다.
public record PushMessage(
        NotificationType type,
        Long gatheringId,
        String gatheringName,
        boolean recordingExtended,
        boolean settlementRecorded) {
    public String body() {
        return type.bodyOf(recordingExtended, settlementRecorded);
    }
}
