package com.symphonia.catalog.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.symphonia.UnitTest;
import com.symphonia.catalog.application.dto.query.CatalogReferencesQuery;
import com.symphonia.catalog.application.dto.result.AnjuPlaceKeywordResult;
import com.symphonia.catalog.application.dto.result.CatalogReferencesResult;
import com.symphonia.catalog.domain.exception.AnjuNotFoundException;
import com.symphonia.catalog.domain.exception.DrinkNotFoundException;
import com.symphonia.catalog.domain.repository.AnjuRepository;
import com.symphonia.catalog.domain.repository.DrinkRepository;
import com.symphonia.catalog.fixture.AnjuFixture;
import com.symphonia.catalog.fixture.DrinkFixture;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

@DisplayName("CatalogQueryService 단위 테스트")
class CatalogQueryServiceTest extends UnitTest {

    private static final Long DRINK_ID = 1L;
    private static final Long ANJU_ID = 2L;

    @InjectMocks private CatalogQueryService catalogQueryService;

    @Mock private DrinkRepository drinkRepository;
    @Mock private AnjuRepository anjuRepository;

    @Nested
    @DisplayName("verify 메서드는")
    class Verify {

        @Nested
        @DisplayName("Drink가 존재하지 않는 경우")
        class WhenDrinkNotFound {

            @Test
            @DisplayName("DrinkNotFoundException을 던진다")
            void shouldThrowDrinkNotFoundException() {
                // given
                given(drinkRepository.findById(DRINK_ID)).willReturn(Optional.empty());

                // when & then
                assertThatThrownBy(() -> catalogQueryService.verify(query()))
                        .isInstanceOf(DrinkNotFoundException.class);
            }
        }

        @Nested
        @DisplayName("Anju가 존재하지 않는 경우")
        class WhenAnjuNotFound {

            @Test
            @DisplayName("AnjuNotFoundException을 던진다")
            void shouldThrowAnjuNotFoundException() {
                // given
                given(drinkRepository.findById(DRINK_ID))
                        .willReturn(Optional.of(DrinkFixture.SOJU.create()));
                given(anjuRepository.findById(ANJU_ID)).willReturn(Optional.empty());

                // when & then
                assertThatThrownBy(() -> catalogQueryService.verify(query()))
                        .isInstanceOf(AnjuNotFoundException.class);
            }
        }

        private CatalogReferencesQuery query() {
            return CatalogReferencesQuery.of(DRINK_ID, ANJU_ID);
        }
    }

    @Nested
    @DisplayName("getReferences 메서드는")
    class GetReferences {

        @Nested
        @DisplayName("Drink가 존재하지 않는 경우")
        class WhenDrinkNotFound {

            @Test
            @DisplayName("DrinkNotFoundException을 던진다")
            void shouldThrowDrinkNotFoundException() {
                // given
                given(drinkRepository.findById(DRINK_ID)).willReturn(Optional.empty());

                // when & then
                assertThatThrownBy(() -> catalogQueryService.getReferences(query()))
                        .isInstanceOf(DrinkNotFoundException.class);
            }
        }

        @Nested
        @DisplayName("Anju가 존재하지 않는 경우")
        class WhenAnjuNotFound {

            @Test
            @DisplayName("AnjuNotFoundException을 던진다")
            void shouldThrowAnjuNotFoundException() {
                // given
                given(drinkRepository.findById(DRINK_ID))
                        .willReturn(Optional.of(DrinkFixture.SOJU.createWithId(DRINK_ID)));
                given(anjuRepository.findById(ANJU_ID)).willReturn(Optional.empty());

                // when & then
                assertThatThrownBy(() -> catalogQueryService.getReferences(query()))
                        .isInstanceOf(AnjuNotFoundException.class);
            }
        }

        @Nested
        @DisplayName("모든 대상이 존재하는 경우")
        class WhenReferencesExist {

            @Test
            @DisplayName("음료와 안주 이름을 CatalogReferencesResult로 반환한다")
            void shouldReturnCatalogReferencesResult() {
                // given
                given(drinkRepository.findById(DRINK_ID))
                        .willReturn(Optional.of(DrinkFixture.SOJU.createWithId(DRINK_ID)));
                given(anjuRepository.findById(ANJU_ID))
                        .willReturn(
                                Optional.of(AnjuFixture.GOLBAENGI_MUCHIM.createWithId(ANJU_ID)));

                // when
                CatalogReferencesResult result = catalogQueryService.getReferences(query());

                // then
                assertThat(result)
                        .isEqualTo(
                                new CatalogReferencesResult(
                                        DrinkFixture.SOJU.getName(),
                                        AnjuFixture.GOLBAENGI_MUCHIM.getName()));
            }
        }

        private CatalogReferencesQuery query() {
            return CatalogReferencesQuery.of(DRINK_ID, ANJU_ID);
        }
    }

    @Nested
    @DisplayName("getAllReferences 메서드는")
    class GetAllReferences {

        private static final Long SECOND_DRINK_ID = 3L;
        private static final Long SECOND_ANJU_ID = 4L;

        @Nested
        @DisplayName("Drink가 하나라도 존재하지 않는 경우")
        class WhenDrinkNotFound {

            @Test
            @DisplayName("DrinkNotFoundException을 던진다")
            void shouldThrowDrinkNotFoundException() {
                // given
                given(drinkRepository.findAllByIds(List.of(DRINK_ID, SECOND_DRINK_ID)))
                        .willReturn(List.of(DrinkFixture.SOJU.createWithId(DRINK_ID)));
                given(anjuRepository.findAllByIds(List.of(ANJU_ID, SECOND_ANJU_ID)))
                        .willReturn(
                                List.of(
                                        AnjuFixture.GOLBAENGI_MUCHIM.createWithId(ANJU_ID),
                                        AnjuFixture.FRIED_CHICKEN.createWithId(SECOND_ANJU_ID)));

                // when & then
                assertThatThrownBy(() -> catalogQueryService.getAllReferences(queries()))
                        .isInstanceOf(DrinkNotFoundException.class);
            }
        }

        @Nested
        @DisplayName("Anju가 하나라도 존재하지 않는 경우")
        class WhenAnjuNotFound {

            @Test
            @DisplayName("AnjuNotFoundException을 던진다")
            void shouldThrowAnjuNotFoundException() {
                // given
                given(drinkRepository.findAllByIds(List.of(DRINK_ID, SECOND_DRINK_ID)))
                        .willReturn(
                                List.of(
                                        DrinkFixture.SOJU.createWithId(DRINK_ID),
                                        DrinkFixture.WINE.createWithId(SECOND_DRINK_ID)));
                given(anjuRepository.findAllByIds(List.of(ANJU_ID, SECOND_ANJU_ID)))
                        .willReturn(List.of(AnjuFixture.GOLBAENGI_MUCHIM.createWithId(ANJU_ID)));

                // when & then
                assertThatThrownBy(() -> catalogQueryService.getAllReferences(queries()))
                        .isInstanceOf(AnjuNotFoundException.class);
            }
        }

        @Nested
        @DisplayName("모든 대상이 존재하는 경우")
        class WhenReferencesExist {

            @Test
            @DisplayName("요청한 순서대로 음료와 안주 이름을 반환한다")
            void shouldReturnCatalogReferencesInRequestedOrder() {
                // given
                given(drinkRepository.findAllByIds(List.of(DRINK_ID, SECOND_DRINK_ID)))
                        .willReturn(
                                List.of(
                                        DrinkFixture.WINE.createWithId(SECOND_DRINK_ID),
                                        DrinkFixture.SOJU.createWithId(DRINK_ID)));
                given(anjuRepository.findAllByIds(List.of(ANJU_ID, SECOND_ANJU_ID)))
                        .willReturn(
                                List.of(
                                        AnjuFixture.FRIED_CHICKEN.createWithId(SECOND_ANJU_ID),
                                        AnjuFixture.GOLBAENGI_MUCHIM.createWithId(ANJU_ID)));

                // when
                List<CatalogReferencesResult> results =
                        catalogQueryService.getAllReferences(queries());

                // then
                assertThat(results)
                        .containsExactly(
                                new CatalogReferencesResult(
                                        DrinkFixture.SOJU.getName(),
                                        AnjuFixture.GOLBAENGI_MUCHIM.getName()),
                                new CatalogReferencesResult(
                                        DrinkFixture.WINE.getName(),
                                        AnjuFixture.FRIED_CHICKEN.getName()));
            }

            @Test
            @DisplayName("같은 음료나 안주를 가리키는 쌍이 여럿이어도 id를 중복 없이 한 번씩만 읽는다")
            void shouldReadEachIdOnce() {
                // given
                given(drinkRepository.findAllByIds(List.of(DRINK_ID)))
                        .willReturn(List.of(DrinkFixture.SOJU.createWithId(DRINK_ID)));
                given(anjuRepository.findAllByIds(List.of(ANJU_ID, SECOND_ANJU_ID)))
                        .willReturn(
                                List.of(
                                        AnjuFixture.GOLBAENGI_MUCHIM.createWithId(ANJU_ID),
                                        AnjuFixture.FRIED_CHICKEN.createWithId(SECOND_ANJU_ID)));

                // when
                List<CatalogReferencesResult> results =
                        catalogQueryService.getAllReferences(
                                List.of(
                                        CatalogReferencesQuery.of(DRINK_ID, ANJU_ID),
                                        CatalogReferencesQuery.of(DRINK_ID, SECOND_ANJU_ID)));

                // then
                assertThat(results).hasSize(2);
                then(drinkRepository).should().findAllByIds(List.of(DRINK_ID));
            }
        }

        private List<CatalogReferencesQuery> queries() {
            return List.of(
                    CatalogReferencesQuery.of(DRINK_ID, ANJU_ID),
                    CatalogReferencesQuery.of(SECOND_DRINK_ID, SECOND_ANJU_ID));
        }
    }

    @Nested
    @DisplayName("getPlaceKeyword 메서드는")
    class GetPlaceKeyword {

        @Nested
        @DisplayName("Anju가 존재하지 않는 경우")
        class WhenAnjuNotFound {

            @Test
            @DisplayName("AnjuNotFoundException을 던진다")
            void shouldThrowAnjuNotFoundException() {
                // given
                given(anjuRepository.findById(ANJU_ID)).willReturn(Optional.empty());

                // when & then
                assertThatThrownBy(() -> catalogQueryService.getPlaceKeyword(ANJU_ID))
                        .isInstanceOf(AnjuNotFoundException.class);
            }
        }

        @Nested
        @DisplayName("Anju가 존재하는 경우")
        class WhenAnjuExists {

            @Test
            @DisplayName("이름과 다른 검색어를 정한 안주는 그 검색어를 반환한다")
            void shouldReturnPlaceKeywordOfAnju() {
                // given
                given(anjuRepository.findById(ANJU_ID))
                        .willReturn(
                                Optional.of(
                                        AnjuFixture.GOLBAENGI_MUCHIM.createWithIdAndPlaceKeyword(
                                                ANJU_ID, "호프")));

                // when
                AnjuPlaceKeywordResult result = catalogQueryService.getPlaceKeyword(ANJU_ID);

                // then
                assertThat(result).isEqualTo(new AnjuPlaceKeywordResult("호프"));
            }

            @Test
            @DisplayName("검색어를 따로 정하지 않은 안주는 이름을 검색어로 반환한다")
            void shouldReturnNameAsPlaceKeywordWhenNotSpecified() {
                // given
                given(anjuRepository.findById(ANJU_ID))
                        .willReturn(
                                Optional.of(AnjuFixture.GOLBAENGI_MUCHIM.createWithId(ANJU_ID)));

                // when
                AnjuPlaceKeywordResult result = catalogQueryService.getPlaceKeyword(ANJU_ID);

                // then
                assertThat(result)
                        .isEqualTo(
                                new AnjuPlaceKeywordResult(AnjuFixture.GOLBAENGI_MUCHIM.getName()));
            }
        }
    }
}
