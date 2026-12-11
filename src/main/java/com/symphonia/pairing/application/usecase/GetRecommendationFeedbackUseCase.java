package com.symphonia.pairing.application.usecase;

import com.symphonia.pairing.application.dto.query.GetRecommendationFeedbackQuery;
import com.symphonia.pairing.application.dto.result.RecommendationFeedbackResult;

public interface GetRecommendationFeedbackUseCase {
    // 추천 점수에 반영할 평점 집계와 회원이 싫어요를 준 조합을 읽는다.
    RecommendationFeedbackResult getRecommendationFeedback(GetRecommendationFeedbackQuery query);
}
