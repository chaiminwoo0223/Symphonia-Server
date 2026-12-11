package com.symphonia.gathering.application.dto.command;

import com.symphonia.gathering.application.dto.query.VerifyGatheringJoinableQuery;

public record JoinGatheringCommand(
        String joinToken,
        String googleIdToken,
        String name,
        String phoneNumber,
        boolean consentAgreed,
        String consentVersion) {
    public VerifyGatheringJoinableQuery toVerifyGatheringJoinableQuery(String googleSubject) {
        return new VerifyGatheringJoinableQuery(
                joinToken, googleSubject, phoneNumber, consentAgreed, consentVersion);
    }

    public AddParticipantCommand toAddParticipantCommand(String googleSubject) {
        return new AddParticipantCommand(
                joinToken, googleSubject, name, phoneNumber, consentAgreed, consentVersion);
    }
}
