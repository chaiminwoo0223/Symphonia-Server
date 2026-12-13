package com.symphonia.catalog.infrastructure.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.symphonia.RedisRepositoryTest;
import com.symphonia.catalog.application.dto.result.CatalogResult;
import com.symphonia.catalog.application.dto.result.CatalogResult.AnjuResult;
import com.symphonia.catalog.application.dto.result.CatalogResult.DrinkResult;
import com.symphonia.catalog.domain.vo.AllergyType;
import com.symphonia.catalog.domain.vo.AnjuBase;
import com.symphonia.catalog.domain.vo.DrinkCategory;
import com.symphonia.catalog.domain.vo.ServingStyle;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("RedisCatalogCache 테스트")
class RedisCatalogCacheTest extends RedisRepositoryTest {

    private static final String KEY = "catalog:v3";
    private static final String CATALOG_FIELD = "catalog";
    private static final String LOOKUPS = "symphonia.catalog.cache.lookups";

    @Autowired private StringRedisTemplate redisTemplate;

    private MeterRegistry meterRegistry;
    private RedisCatalogCache catalogCache;

    // 슬라이스 테스트에는 JsonMapper 빈이 없어 직접 만든다.
    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        catalogCache =
                new RedisCatalogCache(redisTemplate, JsonMapper.builder().build(), meterRegistry);
    }

    @Nested
    @DisplayName("find 메서드는")
    class Find {

        @Test
        @DisplayName("저장한 카탈로그를 모든 필드와 함께 그대로 돌려준다")
        void shouldReturnPutCatalog() {
            // given
            CatalogResult catalog = catalog();
            catalogCache.put(catalog);

            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).contains(catalog);
        }

        @Test
        @DisplayName("버전이 직전에 읽은 것과 같으면 값을 다시 읽지 않고 같은 객체를 돌려준다")
        void shouldReturnSameCatalogWhenVersionIsUnchanged() {
            // given
            catalogCache.put(catalog());
            Optional<CatalogResult> previous = catalogCache.find();
            redisTemplate.opsForHash().put(KEY, CATALOG_FIELD, "깨진 값");

            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).get().isSameAs(previous.orElseThrow());
        }

        @Test
        @DisplayName("같은 카탈로그를 다시 저장하면 같은 객체를 돌려준다")
        void shouldReturnSameCatalogWhenSameCatalogIsPutAgain() {
            // given
            catalogCache.put(catalog());
            Optional<CatalogResult> previous = catalogCache.find();
            catalogCache.put(catalog());

            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).get().isSameAs(previous.orElseThrow());
        }

        @Test
        @DisplayName("한 번 읽은 뒤 값이 바뀌면 새 카탈로그를 돌려준다")
        void shouldReturnNewCatalogWhenValueChangedAfterRead() {
            // given
            catalogCache.put(catalog());
            catalogCache.find();
            CatalogResult updated = new CatalogResult(List.of(), List.of());
            catalogCache.put(updated);

            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).contains(updated);
        }

        @Test
        @DisplayName("한 번 읽은 뒤 키가 사라지면 빈 Optional을 반환한다")
        void shouldReturnEmptyWhenKeyDeletedAfterRead() {
            // given
            catalogCache.put(catalog());
            catalogCache.find();
            redisTemplate.delete(KEY);

            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("캐시에 값이 없으면 빈 Optional을 반환한다")
        void shouldReturnEmptyWhenKeyNotExists() {
            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("값을 역직렬화하지 못하면 예외 없이 빈 Optional을 반환한다")
        void shouldReturnEmptyWhenValueIsBroken() {
            // given
            redisTemplate.opsForHash().put(KEY, CATALOG_FIELD, "깨진 값");

            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("값이 JSON null이면 예외 없이 빈 Optional을 반환한다")
        void shouldReturnEmptyWhenValueIsJsonNull() {
            // given
            redisTemplate.opsForHash().put(KEY, CATALOG_FIELD, "null");

            // when
            Optional<CatalogResult> result = catalogCache.find();

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("find 메서드의 조회 지표는")
    class FindLookupMetrics {

        @Test
        @DisplayName("값이 있으면 hit만 센다")
        void shouldCountHitWhenCatalogExists() {
            // given
            catalogCache.put(catalog());

            // when
            catalogCache.find();

            // then
            assertThat(lookups("hit")).isEqualTo(1);
            assertThat(lookups("miss")).isZero();
            assertThat(lookups("error")).isZero();
        }

        @Test
        @DisplayName("값이 없으면 miss만 센다")
        void shouldCountMissWhenKeyNotExists() {
            // when
            catalogCache.find();

            // then
            assertThat(lookups("hit")).isZero();
            assertThat(lookups("miss")).isEqualTo(1);
            assertThat(lookups("error")).isZero();
        }

        @Test
        @DisplayName("값이 JSON null이면 miss로 센다")
        void shouldCountMissWhenValueIsJsonNull() {
            // given
            redisTemplate.opsForHash().put(KEY, CATALOG_FIELD, "null");

            // when
            catalogCache.find();

            // then
            assertThat(lookups("miss")).isEqualTo(1);
            assertThat(lookups("error")).isZero();
        }

        @Test
        @DisplayName("값을 역직렬화하지 못하면 error만 센다")
        void shouldCountErrorWhenValueIsBroken() {
            // given
            redisTemplate.opsForHash().put(KEY, CATALOG_FIELD, "깨진 값");

            // when
            catalogCache.find();

            // then
            assertThat(lookups("hit")).isZero();
            assertThat(lookups("miss")).isZero();
            assertThat(lookups("error")).isEqualTo(1);
        }

        private double lookups(String result) {
            return meterRegistry.get(LOOKUPS).tag("result", result).counter().count();
        }
    }

    @Nested
    @DisplayName("put 메서드는")
    class Put {

        @Test
        @DisplayName("이미 있는 값을 새 카탈로그로 덮어쓴다")
        void shouldOverwriteExistingCatalog() {
            // given
            catalogCache.put(catalog());
            CatalogResult updated = new CatalogResult(List.of(), List.of());

            // when
            catalogCache.put(updated);

            // then
            assertThat(catalogCache.find()).contains(updated);
        }

        @Test
        @DisplayName("만료 시간을 두고 저장한다")
        void shouldPutWithExpiration() {
            // when
            catalogCache.put(catalog());

            // then
            assertThat(redisTemplate.getExpire(KEY))
                    .isPositive()
                    .isLessThanOrEqualTo(Duration.ofHours(24).toSeconds());
        }
    }

    private CatalogResult catalog() {
        return new CatalogResult(
                List.of(
                        new DrinkResult(
                                1L,
                                10L,
                                DrinkCategory.BEER,
                                "밀맥주",
                                4.5,
                                false,
                                1,
                                2,
                                3,
                                4,
                                5,
                                6L,
                                Set.of(AllergyType.WHEAT)),
                        new DrinkResult(
                                2L,
                                11L,
                                null,
                                "스타일 없는 음료",
                                0.0,
                                true,
                                0,
                                0,
                                0,
                                0,
                                0,
                                0L,
                                Set.of())),
                List.of(
                        new AnjuResult(
                                3L,
                                "견과류",
                                5,
                                4,
                                0,
                                2,
                                1,
                                Set.of(AllergyType.PEANUT, AllergyType.WALNUT),
                                AnjuBase.VEGETABLE,
                                ServingStyle.SNACK,
                                true,
                                7L)));
    }
}
