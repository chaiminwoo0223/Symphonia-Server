package com.symphonia.member.application.service;

import com.symphonia.member.application.dto.result.ConsentVersionResult;
import com.symphonia.member.application.usecase.GetConsentVersionUseCase;
import com.symphonia.member.domain.policy.MemberPolicy;
import org.springframework.stereotype.Service;

@Service
public class GetConsentVersionService implements GetConsentVersionUseCase {
    @Override
    public ConsentVersionResult get() {
        return ConsentVersionResult.from(MemberPolicy.CONSENT_VERSION);
    }
}
