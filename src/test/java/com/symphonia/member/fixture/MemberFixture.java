package com.symphonia.member.fixture;

import com.symphonia.member.domain.entity.Member;
import com.symphonia.member.domain.entity.Role;
import com.symphonia.member.domain.entity.SocialProvider;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MemberFixture {
    KAKAO(
            "kakao123",
            "카카오 멤버",
            "symphonia@kakao.com",
            "https://image.symphonia.com/profile/kakao",
            SocialProvider.KAKAO),

    GOOGLE(
            "google123",
            "구글 멤버",
            "symphonia@google.com",
            "https://image.symphonia.com/profile/google",
            SocialProvider.GOOGLE);

    private final String socialId;
    private final String nickname;
    private final String email;
    private final String profileImage;
    private final SocialProvider socialProvider;

    public Member create() {
        return createWithSocialId(socialId);
    }

    public Member createWithSocialId(String socialId) {
        return build(socialId, nickname, profileImage);
    }

    public Member createWithNickname(String nickname) {
        return build(socialId, nickname, profileImage);
    }

    public Member createWithProfileImage(String profileImage) {
        return build(socialId, nickname, profileImage);
    }

    public Member createWithConsent(String consentVersion, LocalDateTime consentedAt) {
        return Member.of(
                socialId,
                nickname,
                email,
                profileImage,
                socialProvider,
                consentVersion,
                consentedAt);
    }

    private Member build(String socialId, String nickname, String profileImage) {
        return Member.builder()
                .socialId(socialId)
                .nickname(nickname)
                .email(email)
                .profileImage(profileImage)
                .role(Role.ROLE_MEMBER)
                .socialProvider(socialProvider)
                .build();
    }
}
