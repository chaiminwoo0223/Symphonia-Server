package com.symphonia.gathering.application.dto.query;

public record VerifyGatheringJoinableQuery(
        String joinToken,
        String googleSubject,
        String phoneNumber,
        boolean consentAgreed,
        String consentVersion) {}
