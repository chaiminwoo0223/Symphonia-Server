# pairing 추천 규칙

`architecture` 스킬의 하위 문서다. 언제 읽는지는 `SKILL.md`의 하위 문서 표를 참고한다. 근거, 택하지 않은 안, K6 측정 결과는 `docs/decisions/pairing.md`에 있다.

## 조합 점수

- 조합 점수는 음료×안주 점수와 음료×안주 조합(`CombinationId`)별 피드백 점수의 합이다.
- 음료×안주 점수는 맛 유사도에 0.6을 곱한 값에 Harmonize 점수와 대비 점수를 더하고 두 감점을 뺀 뒤, 분위기 가산점을 더한 값이다.
- 맛 유사도는 탄산을 뺀 4축(단맛, 쓴맛, 무게감, 산미)으로 계산하고 정규화 분모는 100이다. `vector(4)`와 `1 - distance / 10`으로 대응한다. 배열 없이 정수 제곱 합으로 계산한다. `MATCH_THRESHOLD`는 0.7이다.
- Harmonize 점수: 음료의 음식 계열 중 하나라도 안주에 맞으면 0.1을 더한다. 태그별 희소도 가중은 넣지 않는다.
- 도수 대비: 도수 15% 이상인 음료와 무게감 4 이상인 안주에 `0.2 × (무게감 − 3) / 2`를 더하고 추천 이유 `RICHNESS_CUTTING`을 붙인다.
- 탄산, 산미 대비: 탄산이나 산미가 4 이상인 음료와 무게감 4 이상인 안주에 `0.2 × max(탄산, 산미) / 5 × (무게감 − 3) / 2`를 더하고 추천 이유 `CARBONATION_ACIDITY_CUTTING`을 붙인다.
- 도수 대비와 탄산, 산미 대비에 둘 다 해당하면 도수 대비만 주고 추천 이유도 `RICHNESS_CUTTING`만 붙인다. 이 판정은 `PairingDrink.cutsRichnessWithCarbonationOrAcidityOf`가 하고, 점수와 추천 이유가 같은 판정을 쓴다.
- 피드백 점수는 `0.1 × (2 × 보정한 좋아요 비율 − 1)`이고, 음료×안주 조합(`CombinationId`)에 붙는다.
- 보정한 좋아요 비율은 요청한 상황(관계 유형과 분위기)의 피드백으로 계산한다. 계산식과 표본이 모자랄 때의 대체 규칙은 "피드백 집계"에 있다.
- 피드백 점수가 반영된 조합 중 보정한 좋아요 비율이 0.6 이상이면 추천 이유 `FEEDBACK_LIKED`를 붙인다. 최소 표본에 못 미치는 집계와 도수 상한이나 알레르기로 걸러진 음료와 안주의 집계는 점수에 반영되지 않으므로 붙이지 않는다. 이 판정은 `PairingRatingSummary.isLiked`가 하고, 점수와 추천 이유가 같은 집계를 쓴다. 문구는 상황을 가리키지 않는다.
- 가벼운 안주 감점은 관계 유형(`BOSS`)만 정한다. 분위기는 감점을 주지 않는다.

## 후보 선정

- 음료×안주 쌍 중 다음 세 가지에 들 수 있는 쌍만 조합으로 만든다. 전체 상위 5개, 스타일별 최고, 무알코올 최고(무알코올 옵션이 필요할 때)다.
- 각 경계값과 1e-9 이내로 가까운 후보도 함께 남긴다.
- 경계 밖이라 조합으로 만들지 않은 쌍이어도 피드백이 있으면 따로 조합으로 만든다.
- 상위 경계의 순위는 밀려나거나 빠지는 조합(감점받은 조합과 회원이 싫어요를 남긴 제외 조합의 합집합) 수만큼 넓힌다. 스타일별 최고와 무알코올 최고는 그 경계에 속한 음료의 밀려나거나 빠지는 조합 수만큼만 넓힌다.
- 순위는 0으로 자르기 전 원점수로 매기고, 응답 점수만 0에서 자른다.
- 추천 사유는 최종 조합에만 계산한다.
- 도수 상한은 catalog의 `GetCatalogUseCase`가 캐시에서 읽은 카탈로그에서 메모리로 거르고, `Pairing`도 같은 규칙을 다시 검사한다. `drink.abv` 인덱스는 두지 않는다.

## 알레르기 제외

- 참석자 알레르기와 겹치는 음료와 안주는 추천에서 뺀다. 둘 다 `Occasion.hasAllergyConflict`가 판정한다.
- 추천 응답은 `drinkAllergyTypes`와 `anjuAllergyTypes`를 담는다.
- 추천 사유 `ALLERGY_EXCLUDED`의 문구는 데이터에 있는 성분만 걸렀다고 말한다("확인된 알레르기 성분을 피했어요").
- 음료가 알레르기로 모두 빠지는 경우의 안내 코드는 두지 않는다.

## 회원이 싫어요를 남긴 조합 제외

- 로그인한 회원이 추천을 요청하면 그 회원이 `DISLIKE`를 남긴 음료×안주 조합(`CombinationId`)을 결과에서 뺀다. 빠진 자리는 다음 순위 조합이 채운다.
- 제외 조합은 조합별 평점 집계(`PairingRatingSummary`)가 아니라 회원의 피드백(`PairingFeedback`)에서 읽는다. 집계의 최소 표본에 못 미쳐도 그 회원에게는 제외한다.
- 경계를 넓히는 데는 도수 상한과 알레르기를 통과한 음료와 안주에 속한 제외 조합만 센다. 이미 걸러진 조합까지 세면 쓸모없는 후보가 늘어난다.
- 제외는 순위를 매긴 직후, 스타일 다양성과 무알코올 보장 전에 한다. 그래서 두 규칙이 제외 조합을 다시 고르지 않는다.
- 회원이 같은 조합에 `LIKE`로 다시 내면 피드백이 바뀌어 그 조합은 다시 추천 대상이 된다.
- 비로그인 요청은 제외 조합을 조회하지 않고 이전과 같은 결과를 낸다. 액세스 토큰이 없거나 만료, 변조된 요청은 401이 아니라 비로그인 요청으로 처리한다. `GET /api/v1/pairings/recommendations`가 `permitAll`이기 때문이다.
- 익명 피드백은 회원 id가 없어 제외에 쓰이지 않는다.
- 싫어요는 그 회원의 추천 제외에만 쓰는 개인 취향 신호다. 싫어요 수와 비율은 응답에 담지 않는다. 다른 사람에게는 좋아한 조합에 붙는 `FEEDBACK_LIKED`만 보인다.

## 추천 응답의 안내

- 추천 응답의 `data`는 추천 목록 `pairings`와 안내 목록 `notices`를 담은 객체다. 안내는 코드(`code`)와 문구(`message`)이고, 해당하지 않으면 빈 목록이다.
- 안내는 `PairingNotice`가 `PairingNoticeContext`로 판정한다. 점수와 추천 이유처럼 도메인이 정한다.
- 코드는 세 가지다. `NO_DRINK_WITHIN_ABV_LIMIT`은 도수 제한에 맞는 술이 없어 추천이 빈 경우다. `NO_ANJU_WITHOUT_ALLERGEN`은 알레르기를 피한 안주가 없어 추천이 빈 경우다. `NO_NON_ALCOHOLIC_DRINK`은 `DRIVER`, `PREGNANT`, `NON_DRINKER`를 골랐는데 결과에 무알코올 음료가 없는 경우다.
- 위 사유 없이 비는 경우는 안내를 담지 않는다.

## 분위기

- 분위기(`MoodType`)는 선택 입력이다. 고르지 않으면 분위기 가산점과 분위기 추천 사유를 주지 않는다.
- 분위기는 후보를 거르지 않는다. 분위기에 어울리는 음료와 안주에 각각 0.05를 더하고, 추천 이유 `MOOD_DRINK_MATCH`, `MOOD_ANJU_MATCH`를 붙인다. 점수와 추천 이유가 같은 판정(`Occasion.moodPrefers`)을 쓴다.
- 우대 조건은 `MoodType`이 행위로 갖고, 적재된 음료 종류와 탄산, 안주의 주재료 계열, 형태, 매운맛 여부만 본다.

| 분위기 | 음료 | 안주 |
|---|---|---|
| `FORMAL` | WINE, WHISKY | APPETIZER이거나 치즈 계열이고, 맵지 않음 |
| `CASUAL` | BEER, SOJU, MAKGEOLLI, HIGHBALL | SNACK이거나 POULTRY, PORK |
| `ROMANTIC` | WINE | APPETIZER이거나 치즈 계열, SWEET |
| `CELEBRATORY` | 탄산 4 이상 | MAIN |

- 종류를 모르는 음료(스타일을 찾지 못한 음료)는 종류로 판정하는 `FORMAL`, `CASUAL`, `ROMANTIC`의 우대를 받지 않는다. `CELEBRATORY`는 종류가 아니라 탄산으로 판정하므로 종류를 몰라도 탄산이 4 이상이면 우대받는다.

## 스타일 다양성

- 점수순 후보에서 스타일(`drinkStyleId`)마다 최고점 조합을 하나씩 먼저 고르고, 스타일 수가 `RECOMMENDATION_LIMIT`보다 적으면 남은 자리를 점수순으로 채운다.
- 무알코올 보장은 그 뒤에 적용한다. 무알코올 보장이 스타일 다양성보다 우선한다.
- 마지막에 점수순으로 한 번 정렬한다.

## 추천 성능

- 필터는 쌍 반복 밖에서 한 번만 적용한다. 음료에만 달린 분위기 가산점과 안주에만 달린 분위기 가산점도 `DrinkAnjuScores`가 반복 밖에서 한 번씩만 계산해 쌍 점수에 더한다.
- 점수를 배열에 담아 세 선정 규칙의 경계를 정렬 없이 한 번에 구하고, 경계를 넘는 쌍만 객체로 만든다.
- 모든 쌍을 훑는 부분(`SelectionThresholds`의 경계 계산)은 스트림이 아니라 반복문으로 둔다. `TopScores`는 경계 이하 점수를 비교 한 번으로 버린다.
- 음식 계열은 `Drink`, `Anju`가 만들 때 비트 집합으로 한 번 계산하고, `CatalogResult.harmonizeMask`로 넘긴다. 쌍마다 `PairingDrink.harmonizesWith`의 비트 AND 한 번으로 판정한다.
- 추천(`RecommendPairingService`)에는 트랜잭션을 두지 않는다. 카탈로그는 트랜잭션 없이 캐시에서 읽고 피드백만 UseCase의 트랜잭션에서 읽어, 캐시에 값이 있으면 DB 커넥션은 피드백을 읽는 동안에만 잡는다.

## 음식 계열(Harmonize)

- 분류 기준은 X-Wines `Harmonize` 상위 20개다. 안주와 Harmonize의 관계는 저장하지 않는다.
- 안주에는 단일값 속성 3개만 둔다. 주재료 계열(`AnjuBase`), 형태(`ServingStyle`: MAIN, APPETIZER, SNACK), 매운맛 여부(`spicy`)다.
- `Harmonize` enum은 태그마다 조건 하나로 `matches(Anju)`를 판정한다. 판정 조건은 CSV 규칙표가 아니라 enum의 행위로 둔다.
- Veal은 BEEF로 흡수하고, Game Meat은 오리를 포함한 GAME 계열로 판정한다. 주재료가 둘인 요리는 대표 계열 하나를 고른다. 21위 이하 태그는 와인을 적재할 때 20개 중 하나로 흡수한다.
- 음료의 음식 계열은 `drink.harmonizes` `VARCHAR(255)[]` 컬럼에 담고, 허용 값은 `ck_drink_harmonizes` 제약(`<@ ARRAY[...]`)으로 막는다. 컬렉션 테이블로 바꾸지 않는다. 안주의 알레르기는 컬렉션 테이블(`anju_allergy_type`)을 유지한다.
- 와인은 X-Wines `Harmonize` 태그를 `wine-harmonize.csv`로 20개 계열에 옮긴다. 규칙표에 없는 태그가 있는 와인은 적재하지 않고 리포트에 남긴다.
- 맥주는 BJCP 스타일별 규칙표 `beer-harmonize.csv`로 정한다. 근거는 Brewers Association 맥주·음식 표의 Suggested Foods 열이고, Cheese, Dessert 열은 쓰지 않는다.
- 시드 소주의 음식 계열은 V8의 PORK, BEEF다. 막걸리, 위스키, 하이볼, 무알코올 음료는 구조화된 근거가 생길 때까지 비워 둔다.

## 안주 무게감 보정

- 안주 무게감은 지방 구간으로 정한 값을 형태로 보정한다. 보정값은 `anju-serving-richness.csv`에 두고 `AnjuRule`이 `(serving, fried)`로 찾아 적용한다. 규칙표에 없는 조합은 보정하지 않는다.
- 튀기지 않은 `SNACK`은 1을 빼되 1보다 낮추지 않는다. 튀긴 안주는 보정하지 않는다.
- 튀김 여부는 매핑표의 `fried` 열에 적는다. 기름에 담가 튀긴 요리만 true이고, 부치거나 굽는 전과 군만두는 false다. 이름으로 판정하지 않는다.
- `fried`는 적재할 때만 쓰고 `Anju`와 DB로 옮기지 않는다.
- K-FIND 100ml 기준 행은 `extract-kfind.py`가 당류와 지방을 성분 합(수분, 단백질, 지방, 탄수화물, 회분)에 대한 비율로 바꾼다.

## 골든 세트

- 라거(카스 프레시): 상위 3위가 모두 Harmonize에 맞고 세 스낵(팝콘, 볶음땅콩, 견과류모둠)을 포함하지 않는지, 1위가 탄산 대비를 받는지, 감자튀김이 후라이드치킨과 동점인지 검증한다.
- 분위기: 레드 와인의 FORMAL과 ROMANTIC, 소주의 CASUAL, 라거의 CELEBRATORY에서 상위 3위가 분위기 사유를 받으면서 분위기를 고르지 않았을 때의 성질(Harmonize, 대비)을 유지하는지 검증한다. 기본 골든 사례는 분위기를 고르지 않은 요청으로 검증한다.

## 피드백 집계

- 음료×안주 조합별 평점 집계(`PairingRatingSummary`)는 피드백 저장 트랜잭션 안에서 UPSERT로 갱신한다. 큐로 비동기 집계하지 않는다.
- 집계는 두 곳에 있다. 전역 집계 `pairing_rating_summary`는 조합마다 모든 상황의 수를 갖고, 상황별 집계 `pairing_situation_rating_summary`는 (관계 유형, 분위기, 조합)마다 수를 갖는다. 피드백을 저장하면 두 집계를 한 트랜잭션에서 함께 갱신한다.
- 상황은 관계 유형과 분위기가 정확히 같은 것이고 `PairingSituation`이 나타낸다. 분위기를 고르지 않은 상황(분위기 NULL)도 하나의 상황이다. 상황별 집계는 `UNIQUE NULLS NOT DISTINCT`로 상황마다 한 행만 허용한다.
- 추천은 전역 표본이 최소 표본(`MINIMUM_SAMPLE`) 이상인 조합만 점수에 반영한다. 상황별 표본은 문턱으로 쓰지 않는다. 요청한 상황의 집계는 전역 집계에 LEFT JOIN해 `PairingRatingSummary`로 한 번에 읽는다. 분위기 NULL 조인에 `IS NOT DISTINCT FROM`을 쓰지 않는다.
- 보정한 좋아요 비율은 `(상황 좋아요 + 10 × 전역 보정 비율) / (상황 표본 + 10)`이고, 전역 보정 비율은 `(전역 좋아요 + 5) / (전역 표본 + 10)`이다. 상황 표본이 적을수록 전역 비율에 가깝고, 0이면 전역 비율과 같아 상황별 피드백이 쌓이기 전의 추천은 바뀌지 않는다.
- 같은 회원이 같은 조합에 다시 낼 때 관계 유형이나 분위기가 바뀌면 이전 상황의 집계에서 이전 평점을 빼고 새 상황의 집계에 새 평점을 더한다. 평점만 바뀌면 전역 집계와 그 상황의 집계가 함께 바뀌고, 상황만 바뀌면 전역 집계는 바뀌지 않는다. 이 변화는 `PairingFeedbackChange`가 도메인에서 계산한다.
- 상황 두 개를 함께 갱신할 때는 `PairingSituation`의 순서(관계 유형, 분위기 순이고 분위기 없음이 먼저)로 갱신한다. 반대 방향으로 옮기는 두 요청이 집계 행을 서로 다른 순서로 잠가 교착하지 않게 하기 위해서다.
- 익명 피드백의 관계 유형과 분위기는 모임 페어링(`gathering_pairing`)에서 오므로 같은 상황별 집계에 더한다.
- 같은 회원이 같은 조합의 첫 피드백을 동시에 내면 나중 요청을 409로 거절하지 않고 다시 낸 피드백으로 처리한다. `PairingFeedbackRepository.saveIfAbsent`가 `ON CONFLICT DO NOTHING`으로 넣고, Service가 그 뒤에 잠가 읽어 새 피드백과 다시 낸 피드백을 가른다.
- 클라이언트의 중복 클릭 방지는 보완책으로만 둔다.

## 피드백 출처

- `pairing_feedback.source`는 피드백을 낸 경로이고 `MEMBER` 또는 `PARTICIPANT`다. 회원이 낸 피드백은 `MEMBER`, 모임 참여자의 익명 피드백은 `PARTICIPANT`다.
- 회원이 탈퇴해 `member_id`가 NULL이 돼도 `source`는 `MEMBER`로 남는다.

## 모임장 선택 신호

- 모임을 파기할 때 모임장이 마지막에 고른 조합 하나를 `pairing_selection_summary`에 (관계 유형, 분위기, 음료, 안주)별 횟수로 더한다. 분위기를 고르지 않은 상황도 하나의 상황이다.
- 개인정보와 모임을 가리키는 값은 담지 않는다. `drink`, `anju`에 FK를 걸지 않는다.
- `PurgeGatheringService`가 `RecordPairingSelectionUseCase`를 같은 트랜잭션에서 불러, 파기와 함께 커밋되거나 롤백된다. 모임 페어링을 지운 호출에서만 센다.

## 내 피드백 조회

- 회원은 `GET /pairings/feedback`로 자기가 낸 피드백을 최근에 낸 순서로 본다. `PairingApi`가 같은 경로의 피드백 기록(`POST`)과 함께 둔다.
- 회원 id로 읽으므로 모임 참여자의 익명 피드백은 담지 않는다. 술과 안주의 id와 이름, 평점, 관계 유형, 분위기, 처음 낸 시각(`submittedAt`)을 담고, 이름은 읽을 때 catalog의 `GetCatalogReferencesUseCase.getAllReferences`로 한 페이지를 한 번에 조회하고 복사해 두지 않는다.
- 페이지는 마지막으로 읽은 피드백 id를 `cursor`로 받는 방식이고, `size`는 기본 20, 최대 50이다. 응답의 `nextCursor`가 null이면 마지막 페이지다. 한 회원의 피드백은 `(member_id, drink_id, anju_id)` unique 인덱스로 읽는다.
