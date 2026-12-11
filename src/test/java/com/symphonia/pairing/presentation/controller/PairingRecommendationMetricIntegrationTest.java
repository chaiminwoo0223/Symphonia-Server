package com.symphonia.pairing.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.symphonia.IntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 추천은 트랜잭션 없이 이벤트를 발행한다. 테스트 트랜잭션이 있으면 리스너가 커밋을 기다리므로 트랜잭션 없이 요청한다.
// 추천은 DB에 쓰지 않아 지울 행이 없고, 카탈로그는 시드로 적재된 행을 읽는다.
@DisplayName("페어링 추천 지표 통합 테스트")
class PairingRecommendationMetricIntegrationTest extends IntegrationTest {

    private static final String RECOMMENDED = "symphonia.pairing.recommended";

    @Autowired private MeterRegistry meterRegistry;

    @Nested
    @DisplayName("GET /api/v1/pairings/recommendations는")
    class Recommend {

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        @DisplayName("트랜잭션 없이 추천에 성공해도 추천 지표를 하나 올린다")
        void shouldIncrementRecommendedCounterWithoutTransaction() throws Exception {
            // given
            double countBefore = recommendedCount();

            // when
            ResultActions response =
                    mockMvc.perform(
                            get("/api/v1/pairings/recommendations")
                                    .param("relationshipType", "FRIEND")
                                    .param("isAdultConfirmed", "true"));

            // then: 지표는 컨텍스트를 같이 쓰는 테스트와 누적되므로 늘어난 만큼만 본다
            response.andExpect(status().isOk());
            assertThat(recommendedCount() - countBefore).isEqualTo(1);
        }
    }

    private double recommendedCount() {
        return meterRegistry.get(RECOMMENDED).counter().count();
    }
}
