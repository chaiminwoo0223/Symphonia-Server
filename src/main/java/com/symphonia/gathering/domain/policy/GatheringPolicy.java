package com.symphonia.gathering.domain.policy;

import com.symphonia.gathering.domain.exception.ConsentRequiredException;
import com.symphonia.gathering.domain.exception.GatheringJoinClosedException;
import com.symphonia.gathering.domain.exception.GatheringPairingClosedException;
import com.symphonia.gathering.domain.exception.GatheringPairingConflictException;
import com.symphonia.gathering.domain.exception.GatheringParticipantCountExceedsLimitException;
import com.symphonia.gathering.domain.exception.GatheringRecordingExtensionClosedException;
import com.symphonia.gathering.domain.exception.GatheringRoundClosedException;
import com.symphonia.gathering.domain.exception.GatheringRoundCountExceedsLimitException;
import com.symphonia.gathering.domain.exception.GatheringSharesSentException;
import com.symphonia.gathering.domain.exception.InvalidGatheringRoundNumberException;
import com.symphonia.gathering.domain.exception.NotGatheringHostException;
import com.symphonia.gathering.domain.exception.OutdatedConsentVersionException;
import com.symphonia.gathering.domain.exception.PairingFeedbackAlreadySubmittedException;
import com.symphonia.gathering.domain.exception.ParticipantAlreadyJoinedException;
import com.symphonia.gathering.domain.exception.ParticipantNotFoundException;
import com.symphonia.gathering.domain.exception.ParticipantPhoneNumberAlreadyUsedException;
import com.symphonia.gathering.domain.exception.ParticipantUnremovableException;
import com.symphonia.gathering.domain.vo.JoinClosedReason;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

public enum GatheringPolicy {
    ;

    // 참여 화면이 안내하는 수집 항목, 목적, 보유 기간 문구의 버전이다. 문구를 바꾸면 이 값도 바꾼다.
    // 2026-11-19: 정산 건의 결제자에게 이름과 휴대폰이 전달된다는 목적을 안내에 더했다.
    // 2026-11-22: 구글 로그인으로 본인을 확인하고 구글 계정의 HMAC을 모임 파기 때까지 보관한다는 목적과 보유 기간을 안내에 더했다.
    public static final String CONSENT_VERSION = "2026-11-22";

    // 모임 생성 후 정산 건을 기록할 수 있는 기간이다. 이 기간이 지나 참여한 사람은 분담에 들어갈 수 없어 참여도 함께 막는다.
    public static final Duration RECORDING_PERIOD = Duration.ofHours(48);

    // 모임장이 한 번 연장하면 기록 기간이 이만큼 늘어난다. 술자리를 미리 열어 두었다가 도중에 기간이 끝나는 일을 막는다.
    public static final Duration RECORDING_EXTENSION = Duration.ofHours(48);

    // 빈 차수가 무제한 쌓이지 않도록 한 모임의 차수 수를 제한한다.
    public static final int MAX_ROUND_COUNT = 10;

    // 참여 QR을 가진 사람은 누구나 참여할 수 있어서, 가짜 참여로 참여자가 끝없이 늘지 않도록 한 모임의 참여자 수를 제한한다.
    // 정산 API는 호출마다 참여자 전원의 이름과 휴대폰을 복호화하므로 참여자가 늘면 모든 정산 요청이 느려진다.
    // 더치페이 모임이 20명을 넘는 경우는 드물다. 이미 넘은 모임은 줄이지 않고 새 참여만 막는다.
    public static final int MAX_PARTICIPANT_COUNT = 20;

    // 결제자 혼자서는 나눌 상대가 없으므로, 정산할 수 있는 모임은 참여자가 이 수 이상이다.
    public static final int MIN_SETTLEABLE_PARTICIPANT_COUNT = 2;

    public static boolean isWithinRecordingPeriod(
            LocalDateTime recordingClosesAt, LocalDateTime now) {
        return now.isBefore(recordingClosesAt);
    }

    public static boolean isParticipantLimitReached(int participantCount) {
        return participantCount >= MAX_PARTICIPANT_COUNT;
    }

    // 참여할 때 검증하는 순서와 같게 기간을 먼저 보므로, 둘 다 해당하면 기간 만료로 알린다.
    public static Optional<JoinClosedReason> findJoinClosedReason(
            LocalDateTime recordingClosesAt, LocalDateTime now, int participantCount) {
        if (!isWithinRecordingPeriod(recordingClosesAt, now)) {
            return Optional.of(JoinClosedReason.PERIOD_EXPIRED);
        }
        if (isParticipantLimitReached(participantCount)) {
            return Optional.of(JoinClosedReason.PARTICIPANT_LIMIT_REACHED);
        }

        return Optional.empty();
    }

    public static LocalDateTime recordingClosesAt(
            LocalDateTime openedAt, boolean recordingExtended) {
        return openedAt.plus(recordingPeriod(recordingExtended));
    }

    public static Duration recordingPeriod(boolean recordingExtended) {
        return recordingExtended ? RECORDING_PERIOD.plus(RECORDING_EXTENSION) : RECORDING_PERIOD;
    }

    // 참여 요청 전체를 검증한다. 둘 이상 해당하면 먼저 검사한 에러를 알리므로 순서를 바꾸지 않는다.
    public static void validateJoin(
            LocalDateTime recordingClosesAt,
            LocalDateTime now,
            boolean consentAgreed,
            String consentVersion,
            boolean joinedByGoogleAccount,
            boolean phoneNumberUsed,
            int participantCount) {
        validateJoinable(recordingClosesAt, now);
        validateConsent(consentAgreed, consentVersion);
        validateGoogleAccountNotJoined(joinedByGoogleAccount);
        validatePhoneNumberNotUsed(phoneNumberUsed);
        validateParticipantAddable(participantCount);
    }

    public static void validateJoinable(LocalDateTime recordingClosesAt, LocalDateTime now) {
        if (!isWithinRecordingPeriod(recordingClosesAt, now)) {
            throw new GatheringJoinClosedException();
        }
    }

    // 기록 기간이 끝난 모임은 연장하지 않는다. 연장은 기간이 끝나기 전에 모임장이 미리 하는 일이다.
    public static void validateRecordingExtendable(
            LocalDateTime recordingClosesAt, LocalDateTime now) {
        if (!isWithinRecordingPeriod(recordingClosesAt, now)) {
            throw new GatheringRecordingExtensionClosedException();
        }
    }

    public static void validateParticipantAddable(int participantCount) {
        if (isParticipantLimitReached(participantCount)) {
            throw new GatheringParticipantCountExceedsLimitException();
        }
    }

    // 정산 건을 기록할 수 없는 기간에는 차수를 늘릴 이유가 없다.
    public static void validateRoundAddable(LocalDateTime recordingClosesAt, LocalDateTime now) {
        if (!isWithinRecordingPeriod(recordingClosesAt, now)) {
            throw new GatheringRoundClosedException();
        }
    }

    // 상한을 넘는 번호는 얼마나 건너뛰었든 상한 초과가 원인이라 먼저 거절한다. 상한 안에서는 마지막 차수의 다음 번호까지만
    // 추가할 수 있어 번호가 빈틈없이 이어진다.
    public static void validateRoundNumber(int requestedNumber, int lastRoundNumber) {
        if (requestedNumber > MAX_ROUND_COUNT) {
            throw new GatheringRoundCountExceedsLimitException();
        }
        if (requestedNumber > lastRoundNumber + 1) {
            throw new InvalidGatheringRoundNumberException();
        }
    }

    // 바뀌기 전 안내를 띄운 화면에서 받은 동의는 무엇에 동의했는지 입증할 수 없어 거절한다.
    public static void validateConsent(boolean consentAgreed, String consentVersion) {
        if (!consentAgreed) {
            throw new ConsentRequiredException();
        }
        if (!CONSENT_VERSION.equals(consentVersion)) {
            throw new OutdatedConsentVersionException();
        }
    }

    public static void validateGoogleAccountNotJoined(boolean alreadyJoined) {
        if (alreadyJoined) {
            throw new ParticipantAlreadyJoinedException();
        }
    }

    public static void validatePhoneNumberNotUsed(boolean alreadyUsed) {
        if (alreadyUsed) {
            throw new ParticipantPhoneNumberAlreadyUsedException();
        }
    }

    public static void validateParticipantExists(boolean exists) {
        if (!exists) {
            throw new ParticipantNotFoundException();
        }
    }

    // 취소하지 않은 정산 건의 결제자나 분담금 인원은 받을 돈이 걸려 있어 철회하거나 제거할 수 없다. 모임장이 정산 건을 고쳐 빼거나 취소한 뒤에 할 수 있다. 결제자는
    // 정산 건에서 뺄 수 없어 취소해야 한다.
    // 취소한 정산 건에만 든 참여자는 허용한다. 취소 이력은 그대로 두고 참여자 행만 익명화한다.
    public static void validateParticipantRemovable(boolean inUncancelledSettlement) {
        if (inUncancelledSettlement) {
            throw new ParticipantUnremovableException();
        }
    }

    // 보낸 분담금이 있는 모임을 지우면 참여자가 분담금 상태를 확인할 수 없고, 결제자가 받을 돈의 기록도 사라진다.
    public static void validateDeletable(boolean sharesSent) {
        if (sharesSent) {
            throw new GatheringSharesSentException();
        }
    }

    public static void validateHost(Long hostMemberId, Long memberId) {
        if (!hostMemberId.equals(memberId)) {
            throw new NotGatheringHostException();
        }
    }

    // 모임장은 기록 기간 안에만 페어링을 고르거나 바꾼다. 실제로 먹은 조합을 바로잡는 기능이라 술자리가 끝나면 쓸 일이 없다.
    // 또 참여자가 피드백을 내는 동안 묻는 조합이 바뀌는 기간을 줄이기 위해서다.
    public static void validatePairingChangeable(
            LocalDateTime recordingClosesAt, LocalDateTime now) {
        if (!isWithinRecordingPeriod(recordingClosesAt, now)) {
            throw new GatheringPairingClosedException();
        }
    }

    // 참여자가 피드백 카드를 보는 동안 모임장이 페어링을 바꾸면, 참여자가 보지 못한 조합에 평점이 붙는다.
    public static void validatePairingNotChanged(boolean sameCombination) {
        if (!sameCombination) {
            throw new GatheringPairingConflictException();
        }
    }

    public static void validatePairingFeedbackNotSubmitted(boolean submitted) {
        if (submitted) {
            throw new PairingFeedbackAlreadySubmittedException();
        }
    }
}
