package com.symphonia.member.application.dto.result;

public record ConsentVersionResult(String consentVersion) {
    public static ConsentVersionResult from(String consentVersion) {
        return new ConsentVersionResult(consentVersion);
    }
}
