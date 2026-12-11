package com.symphonia.pairing.application.service;

import com.symphonia.catalog.application.dto.query.CatalogReferencesQuery;
import com.symphonia.catalog.application.dto.result.CatalogReferencesResult;
import com.symphonia.catalog.application.usecase.GetCatalogReferencesUseCase;
import com.symphonia.common.annotation.QueryService;
import com.symphonia.pairing.application.dto.query.GetMemberPairingFeedbacksQuery;
import com.symphonia.pairing.application.dto.query.GetRecommendationFeedbackQuery;
import com.symphonia.pairing.application.dto.result.MemberPairingFeedbackResult;
import com.symphonia.pairing.application.dto.result.MemberPairingFeedbacksResult;
import com.symphonia.pairing.application.dto.result.RecommendationFeedbackResult;
import com.symphonia.pairing.application.usecase.GetMemberPairingFeedbacksUseCase;
import com.symphonia.pairing.application.usecase.GetRecommendationFeedbackUseCase;
import com.symphonia.pairing.domain.entity.PairingFeedback;
import com.symphonia.pairing.domain.repository.PairingFeedbackRepository;
import com.symphonia.pairing.domain.repository.PairingRatingSummaryRepository;
import com.symphonia.pairing.domain.vo.CombinationId;
import com.symphonia.pairing.domain.vo.PairingRatingSummary;
import com.symphonia.pairing.domain.vo.PairingSituation;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;

@QueryService
@RequiredArgsConstructor
public class PairingFeedbackQueryService
        implements GetMemberPairingFeedbacksUseCase, GetRecommendationFeedbackUseCase {
    private final PairingFeedbackRepository pairingFeedbackRepository;
    private final PairingRatingSummaryRepository pairingRatingSummaryRepository;
    private final GetCatalogReferencesUseCase getCatalogReferencesUseCase;

    // 다음 페이지가 있는지 알려고 한 건을 더 읽는다. 익명 피드백은 회원 id가 없어 읽히지 않는다.
    // 이름은 피드백에 복사해 두지 않고 읽을 때마다 catalog에서 가져온다. 피드백은 술과 안주를 FK로 참조하므로 대상이 사라지지 않는다.
    @Override
    public MemberPairingFeedbacksResult getFeedbacks(GetMemberPairingFeedbacksQuery query) {
        List<PairingFeedback> fetched =
                pairingFeedbackRepository.findAllByMemberIdBeforeId(
                        query.memberId(), query.cursor(), query.size() + 1);
        List<PairingFeedback> page = fetched.stream().limit(query.size()).toList();
        Long nextCursor = fetched.size() > query.size() ? page.getLast().getId() : null;

        return MemberPairingFeedbacksResult.of(toResults(page), nextCursor);
    }

    @Override
    public RecommendationFeedbackResult getRecommendationFeedback(
            GetRecommendationFeedbackQuery query) {
        List<PairingRatingSummary> ratingSummaries =
                pairingRatingSummaryRepository.findAllWithSampleAtLeast(
                        PairingRatingSummary.MINIMUM_SAMPLE,
                        PairingSituation.of(query.relationshipType(), query.moodType()));

        return RecommendationFeedbackResult.of(
                ratingSummaries, dislikedCombinationsOf(query.memberId()));
    }

    // 피드백마다 이름을 따로 읽으면 한 페이지에 최대 size의 두 배만큼 조회하므로, 쌍을 모아 한 번에 읽는다.
    private List<MemberPairingFeedbackResult> toResults(List<PairingFeedback> page) {
        List<CatalogReferencesResult> catalogReferences =
                getCatalogReferencesUseCase.getAllReferences(
                        page.stream()
                                .map(
                                        feedback ->
                                                CatalogReferencesQuery.of(
                                                        feedback.getDrinkId(),
                                                        feedback.getAnjuId()))
                                .toList());

        return IntStream.range(0, page.size())
                .mapToObj(
                        index ->
                                MemberPairingFeedbackResult.of(
                                        page.get(index), catalogReferences.get(index)))
                .toList();
    }

    // 비로그인 요청은 제외할 조합이 없고 피드백도 조회하지 않는다.
    private Set<CombinationId> dislikedCombinationsOf(Long memberId) {
        return memberId == null
                ? Set.of()
                : pairingFeedbackRepository.findDislikedCombinationsByMemberId(memberId);
    }
}
