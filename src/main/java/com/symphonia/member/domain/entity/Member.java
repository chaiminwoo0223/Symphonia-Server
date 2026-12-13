package com.symphonia.member.domain.entity;

import com.symphonia.member.domain.policy.MemberPolicy;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Member {
    private Long id;
    private String socialId;
    private String nickname;
    private String email;
    private String profileImage;
    private Role role;
    private SocialProvider socialProvider;
    private String consentVersion;
    private LocalDateTime consentedAt;

    public static Member of(
            String socialId,
            String nickname,
            String email,
            String profileImage,
            SocialProvider socialProvider,
            String consentVersion,
            LocalDateTime consentedAt) {
        return Member.builder()
                .socialId(socialId)
                .nickname(MemberPolicy.truncateNickname(nickname))
                .email(email)
                .profileImage(profileImage)
                .role(Role.ROLE_MEMBER)
                .socialProvider(socialProvider)
                .consentVersion(consentVersion)
                .consentedAt(consentedAt)
                .build();
    }

    public void update(String nickname) {
        this.nickname = nickname;
    }
}
