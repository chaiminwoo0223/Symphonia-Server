package com.symphonia.member.presentation.controller;

import com.symphonia.common.response.StandardResponse;
import com.symphonia.member.application.dto.command.DeleteMemberCommand;
import com.symphonia.member.application.dto.result.ConsentVersionResult;
import com.symphonia.member.application.dto.result.MemberResult;
import com.symphonia.member.application.dto.result.WithdrawalCheckResult;
import com.symphonia.member.application.service.MemberCommandService;
import com.symphonia.member.application.service.MemberQueryService;
import com.symphonia.member.application.usecase.CheckWithdrawalUseCase;
import com.symphonia.member.application.usecase.GetConsentVersionUseCase;
import com.symphonia.member.presentation.api.MemberApi;
import com.symphonia.member.presentation.dto.request.UpdateMemberRequest;
import com.symphonia.member.presentation.dto.response.ConsentVersionResponse;
import com.symphonia.member.presentation.dto.response.MemberResponse;
import com.symphonia.member.presentation.dto.response.UpdateMemberResponse;
import com.symphonia.member.presentation.dto.response.WithdrawalCheckResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MemberController implements MemberApi {
    private final MemberQueryService memberQueryService;
    private final MemberCommandService memberCommandService;
    private final CheckWithdrawalUseCase checkWithdrawalUseCase;
    private final GetConsentVersionUseCase getConsentVersionUseCase;

    @Override
    public ResponseEntity<StandardResponse<ConsentVersionResponse>> getConsentVersion() {
        ConsentVersionResult result = getConsentVersionUseCase.get();
        ConsentVersionResponse response = ConsentVersionResponse.from(result);

        return ResponseEntity.status(HttpStatus.OK)
                .body(StandardResponse.success(HttpStatus.OK, response));
    }

    @Override
    public ResponseEntity<StandardResponse<MemberResponse>> get(String memberId) {
        MemberResult result = memberQueryService.getById(Long.parseLong(memberId));
        MemberResponse response = MemberResponse.from(result);

        return ResponseEntity.status(HttpStatus.OK)
                .body(StandardResponse.success(HttpStatus.OK, response));
    }

    @Override
    public ResponseEntity<StandardResponse<UpdateMemberResponse>> update(
            String memberId, UpdateMemberRequest request) {
        MemberResult result =
                memberCommandService.update(Long.parseLong(memberId), request.toCommand());
        UpdateMemberResponse response = UpdateMemberResponse.from(result);

        return ResponseEntity.status(HttpStatus.OK)
                .body(StandardResponse.success(HttpStatus.OK, response));
    }

    @Override
    public ResponseEntity<StandardResponse<WithdrawalCheckResponse>> checkWithdrawal(
            String memberId) {
        WithdrawalCheckResult result = checkWithdrawalUseCase.check(Long.parseLong(memberId));
        WithdrawalCheckResponse response = WithdrawalCheckResponse.from(result);

        return ResponseEntity.status(HttpStatus.OK)
                .body(StandardResponse.success(HttpStatus.OK, response));
    }

    @Override
    public ResponseEntity<StandardResponse<Void>> delete(
            String memberId, Authentication authentication, HttpServletRequest httpRequest) {
        String accessToken = (String) authentication.getCredentials();
        DeleteMemberCommand command =
                DeleteMemberCommand.of(
                        Long.parseLong(memberId), accessToken, httpRequest.getRemoteAddr());
        memberCommandService.delete(command);

        return ResponseEntity.status(HttpStatus.NO_CONTENT)
                .body(StandardResponse.success(HttpStatus.NO_CONTENT));
    }
}
