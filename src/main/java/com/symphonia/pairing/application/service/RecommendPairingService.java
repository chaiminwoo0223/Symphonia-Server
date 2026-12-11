package com.symphonia.pairing.application.service;

import com.symphonia.catalog.application.dto.query.CatalogQuery;
import com.symphonia.catalog.application.dto.result.CatalogResult;
import com.symphonia.catalog.application.dto.result.CatalogResult.AnjuResult;
import com.symphonia.catalog.application.dto.result.CatalogResult.DrinkResult;
import com.symphonia.catalog.application.usecase.GetCatalogUseCase;
import com.symphonia.pairing.application.dto.query.RecommendPairingQuery;
import com.symphonia.pairing.application.dto.result.PairingRecommendationResult;
import com.symphonia.pairing.application.dto.result.RecommendationFeedbackResult;
import com.symphonia.pairing.application.event.PairingRecommendedEvent;
import com.symphonia.pairing.application.usecase.GetRecommendationFeedbackUseCase;
import com.symphonia.pairing.application.usecase.RecommendPairingUseCase;
import com.symphonia.pairing.domain.vo.FlavorProfile;
import com.symphonia.pairing.domain.vo.Occasion;
import com.symphonia.pairing.domain.vo.Pairing;
import com.symphonia.pairing.domain.vo.PairingAnju;
import com.symphonia.pairing.domain.vo.PairingDrink;
import com.symphonia.pairing.domain.vo.PairingNotice;
import com.symphonia.pairing.domain.vo.PairingNoticeContext;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

// 점수를 계산하는 동안 DB 커넥션을 잡지 않도록 트랜잭션을 두지 않는다. 카탈로그와 피드백은 각 UseCase가 자기 트랜잭션에서 읽는다.
@Service
@RequiredArgsConstructor
public class RecommendPairingService implements RecommendPairingUseCase {
    private final GetCatalogUseCase getCatalogUseCase;
    private final GetRecommendationFeedbackUseCase getRecommendationFeedbackUseCase;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public PairingRecommendationResult recommend(RecommendPairingQuery query) {
        Occasion occasion =
                Occasion.of(
                        query.relationshipType(),
                        query.moodType(),
                        query.attendeeConstraints(),
                        query.attendeeAllergies());

        CatalogResult catalog = getCatalogUseCase.get(CatalogQuery.of(occasion.maxAbv()));
        List<PairingDrink> drinks =
                catalog.drinks().stream().map(RecommendPairingService::toPairingDrink).toList();
        List<PairingAnju> anjus =
                catalog.anjus().stream().map(RecommendPairingService::toPairingAnju).toList();

        RecommendationFeedbackResult feedback =
                getRecommendationFeedbackUseCase.getRecommendationFeedback(
                        query.toGetRecommendationFeedbackQuery());

        List<Pairing> pairings =
                Pairing.recommend(
                        drinks,
                        anjus,
                        feedback.ratingSummaries(),
                        feedback.dislikedCombinations(),
                        occasion);
        List<PairingNotice> notices =
                PairingNotice.allApplicableTo(
                        PairingNoticeContext.of(drinks, anjus, occasion, pairings));

        eventPublisher.publishEvent(new PairingRecommendedEvent());

        return PairingRecommendationResult.of(pairings, notices);
    }

    private static PairingDrink toPairingDrink(DrinkResult drink) {
        return PairingDrink.of(
                drink.id(),
                drink.drinkStyleId(),
                drink.category(),
                drink.name(),
                drink.abv(),
                drink.nonAlcoholic(),
                FlavorProfile.of(
                        drink.sweetness(),
                        drink.bitterness(),
                        drink.carbonation(),
                        drink.richness(),
                        drink.acidity()),
                drink.harmonizeMask(),
                drink.allergyTypes());
    }

    private static PairingAnju toPairingAnju(AnjuResult anju) {
        return PairingAnju.of(
                anju.id(),
                anju.name(),
                FlavorProfile.of(
                        anju.sweetness(),
                        anju.bitterness(),
                        anju.carbonation(),
                        anju.richness(),
                        anju.acidity()),
                anju.allergyTypes(),
                anju.base(),
                anju.serving(),
                anju.spicy(),
                anju.harmonizeMask());
    }
}
