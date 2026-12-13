package com.symphonia.gathering.application.usecase;

import com.symphonia.gathering.application.dto.result.ClosingGatheringsResult;
import java.time.Duration;

public interface GetClosingGatheringsUseCase {
    // 기록 마감까지 남은 시간이 within 이하이고 정산할 수 있는 모임을 정산 건 존재 여부와 함께 돌려준다.
    ClosingGatheringsResult getClosingWithin(Duration within);
}
