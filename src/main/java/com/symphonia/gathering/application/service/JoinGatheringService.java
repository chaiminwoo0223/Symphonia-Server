package com.symphonia.gathering.application.service;

import com.symphonia.auth.application.usecase.VerifySocialTokenUseCase;
import com.symphonia.gathering.application.dto.command.JoinGatheringCommand;
import com.symphonia.gathering.application.dto.result.ParticipantResult;
import com.symphonia.gathering.application.usecase.AddParticipantUseCase;
import com.symphonia.gathering.application.usecase.JoinGatheringUseCase;
import com.symphonia.gathering.application.usecase.VerifyGatheringJoinableUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 구글 ID 토큰 검증은 외부 호출이라 트랜잭션 밖에서 하고, 저장은 트랜잭션을 여는 UseCase에 맡긴다.
// 검증 동안 DB 커넥션을 쥐지 않기 위해서다.
// 상한이 찬 모임의 요청은 잠금 없는 조회에서 거절한다. 같은 모임의 요청이 몰릴 때 거절될 요청까지 모임 행 잠금을 차례로 기다리지 않게 하기 위해서다.
@Service
@RequiredArgsConstructor
public class JoinGatheringService implements JoinGatheringUseCase {
    // auth의 SocialClient 구현체 이름이다. 참여자의 본인 확인에는 구글만 쓴다.
    private static final String GOOGLE_PROVIDER = "google";

    private final VerifySocialTokenUseCase verifySocialTokenUseCase;
    private final VerifyGatheringJoinableUseCase verifyGatheringJoinableUseCase;
    private final AddParticipantUseCase addParticipantUseCase;

    // 구글 ID 토큰은 본인 확인에만 쓰고 sub 외의 값은 읽지 않는다.
    @Override
    public ParticipantResult join(JoinGatheringCommand command) {
        String googleSubject =
                verifySocialTokenUseCase
                        .verify(GOOGLE_PROVIDER, command.googleIdToken())
                        .socialId();
        verifyGatheringJoinableUseCase.verify(
                command.toVerifyGatheringJoinableQuery(googleSubject));

        return addParticipantUseCase.add(command.toAddParticipantCommand(googleSubject));
    }
}
