package com.symphonia.notification.infrastructure.jpa;

import com.symphonia.notification.domain.vo.ClosingReminderKey;
import com.symphonia.notification.domain.vo.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 쓰기는 ClosingReminderJpaRepository의 쿼리로만 하므로 읽기에만 쓴다.
@Entity
@Table(name = "closing_reminder")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClosingReminderJpaEntity {
    @EmbeddedId private Key key;

    @Column(nullable = false)
    private LocalDateTime claimedAt;

    private LocalDateTime sentAt;

    public ClosingReminderKey toDomain() {
        return new ClosingReminderKey(key.gatheringId(), key.recordingClosesAt(), key.type());
    }

    @Embeddable
    public record Key(
            Long gatheringId,
            LocalDateTime recordingClosesAt,
            @Enumerated(EnumType.STRING) NotificationType type)
            implements Serializable {
        public static Key from(ClosingReminderKey key) {
            return new Key(key.gatheringId(), key.recordingClosesAt(), key.type());
        }
    }
}
