package com.symphonia.member.presentation;

public final class MemberEndpoints {
    private MemberEndpoints() {}

    private static final String BASE = "/api/v1/members";

    public static final String CONSENT = BASE + "/consent";
    public static final String ME = BASE + "/me";
    public static final String WITHDRAWAL_CHECK = ME + "/withdrawal-check";
}
