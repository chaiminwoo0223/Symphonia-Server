package com.symphonia.pairing.application.dto.result;

import com.symphonia.pairing.domain.vo.CombinationId;
import com.symphonia.pairing.domain.vo.PairingRatingSummary;
import java.util.List;
import java.util.Set;

public record RecommendationFeedbackResult(
        List<PairingRatingSummary> ratingSummaries, Set<CombinationId> dislikedCombinations) {
    public static RecommendationFeedbackResult of(
            List<PairingRatingSummary> ratingSummaries, Set<CombinationId> dislikedCombinations) {
        return new RecommendationFeedbackResult(ratingSummaries, dislikedCombinations);
    }
}
