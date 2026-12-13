package com.symphonia.member.domain.policy;

import com.symphonia.member.domain.exception.AdultConfirmationRequiredException;
import com.symphonia.member.domain.exception.ConsentRequiredException;
import com.symphonia.member.domain.exception.MemberAlreadyExistsException;
import com.symphonia.member.domain.exception.OutdatedConsentVersionException;

public enum MemberPolicy {
    ;

    // member.nickname 컬럼은 255자이지만, 화면에 그대로 보여 주는 값이라 더 짧게 제한한다.
    // UpdateMemberRequest.nickname의 @Size(max)는 리터럴이라 이 값을 바꿀 때 함께 바꾼다.
    public static final int MAX_NICKNAME_LENGTH = 20;

    // 가입할 때 동의받는 이용약관과 개인정보 처리방침의 버전이다. 문서를 바꾸면 이 값도 함께 바꾼다.
    public static final String CONSENT_VERSION = "2026-12-13";

    // 바뀌기 전 약관을 띄운 화면에서 받은 동의는 무엇에 동의했는지 입증할 수 없어 거절한다.
    public static void validateConsent(boolean consentAgreed, String consentVersion) {
        if (!consentAgreed) {
            throw new ConsentRequiredException();
        }
        if (!CONSENT_VERSION.equals(consentVersion)) {
            throw new OutdatedConsentVersionException();
        }
    }

    // 생년월일은 받지 않고 본인이 성인이라고 확인한 값만 받는다.
    public static void validateAdult(boolean adultConfirmed) {
        if (!adultConfirmed) {
            throw new AdultConfirmationRequiredException();
        }
    }

    public static void validateNotDuplicated(boolean exists) {
        if (exists) {
            throw new MemberAlreadyExistsException();
        }
    }

    // 소셜 닉네임은 우리가 정한 길이를 지키지 않으므로 가입을 거절하지 않고 잘라서 저장한다.
    // 길이는 @Size와 같은 UTF-16 단위로 센다.
    public static String truncateNickname(String nickname) {
        if (nickname.length() <= MAX_NICKNAME_LENGTH) {
            return nickname;
        }

        return nickname.substring(0, cutIndex(nickname));
    }

    // 자르는 위치가 이모지 같은 서로게이트 쌍의 한가운데이면 그 쌍 앞에서 자른다.
    private static int cutIndex(String nickname) {
        boolean splitsSurrogatePair =
                Character.isHighSurrogate(nickname.charAt(MAX_NICKNAME_LENGTH - 1));

        return splitsSurrogatePair ? MAX_NICKNAME_LENGTH - 1 : MAX_NICKNAME_LENGTH;
    }
}
