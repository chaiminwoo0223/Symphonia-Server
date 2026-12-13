package com.symphonia.auth.application.dto.command;

import com.symphonia.common.audit.HasIp;

public record SignupCommand(
        String provider,
        String token,
        boolean consentAgreed,
        String consentVersion,
        boolean adultConfirmed,
        String ip)
        implements HasIp {}
