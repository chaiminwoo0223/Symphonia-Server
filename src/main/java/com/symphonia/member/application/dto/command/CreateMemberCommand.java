package com.symphonia.member.application.dto.command;

import com.symphonia.member.domain.entity.SocialProvider;

public record CreateMemberCommand(
        String socialId,
        String nickname,
        String email,
        String profileImage,
        SocialProvider socialProvider,
        boolean consentAgreed,
        String consentVersion,
        boolean adultConfirmed) {}
