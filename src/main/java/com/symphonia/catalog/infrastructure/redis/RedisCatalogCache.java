package com.symphonia.catalog.infrastructure.redis;

import com.symphonia.catalog.application.cache.CatalogCache;
import com.symphonia.catalog.application.dto.result.CatalogResult;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// 키 이름의 v2는 값의 형식 버전이다. CatalogResult의 필드를 바꾸면 옛 값이 빈 값으로 읽혀도 오류가 나지 않으므로 버전을 올린다.
// 만료 시간은 마이그레이션처럼 적재 러너를 거치지 않는 변경이 캐시에 영구히 남지 않게 하는 안전망이다.
// 조회 결과는 symphonia.catalog.cache.lookups의 result 라벨(hit, miss, error)로 센다.
// 캐시를 읽지 못한 요청은 DB로 가므로 error 비율이 오르면 Redis부터 본다.
// 첫 조회가 생기기 전에도 지표가 0으로 보이도록 카운터는 시작할 때 모두 등록한다.
@Slf4j
@Component
public class RedisCatalogCache implements CatalogCache {
    private static final String KEY = "catalog:v2";
    private static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;
    private final Counter hitCounter;
    private final Counter missCounter;
    private final Counter errorCounter;
    // 직전에 읽은 값이다. 값이 같으면 다시 역직렬화하지 않고, 요청들이 같은 객체를 함께 읽는다.
    private volatile LastRead lastRead;

    public RedisCatalogCache(
            StringRedisTemplate redisTemplate, JsonMapper jsonMapper, MeterRegistry meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
        hitCounter = lookupCounter(meterRegistry, "hit");
        missCounter = lookupCounter(meterRegistry, "miss");
        errorCounter = lookupCounter(meterRegistry, "error");
    }

    @Override
    public Optional<CatalogResult> find() {
        try {
            Optional<CatalogResult> catalog =
                    Optional.ofNullable(redisTemplate.opsForValue().get(KEY)).map(this::toCatalog);
            countLookup(catalog);

            return catalog;
        } catch (DataAccessException | JacksonException e) {
            errorCounter.increment();
            log.warn("카탈로그 캐시를 읽지 못해 DB에서 조회합니다. 원인: {}", e.toString());
            return Optional.empty();
        }
    }

    @Override
    public void put(CatalogResult catalog) {
        try {
            redisTemplate.opsForValue().set(KEY, jsonMapper.writeValueAsString(catalog), TTL);
        } catch (DataAccessException | JacksonException e) {
            log.warn("카탈로그 캐시를 저장하지 못했습니다. 원인: {}", e.toString());
        }
    }

    private static Counter lookupCounter(MeterRegistry meterRegistry, String result) {
        return Counter.builder("symphonia.catalog.cache.lookups")
                .description("카탈로그 캐시 조회 수")
                .tag("result", result)
                .register(meterRegistry);
    }

    // 값이 JSON null이면 null을 돌려주고, 이 경우 map이 빈 Optional로 만든다.
    private CatalogResult toCatalog(String json) {
        LastRead last = lastRead;
        if (last != null && last.json().equals(json)) {
            return last.catalog();
        }
        CatalogResult catalog = jsonMapper.readValue(json, CatalogResult.class);
        lastRead = new LastRead(json, catalog);

        return catalog;
    }

    private void countLookup(Optional<CatalogResult> catalog) {
        if (catalog.isPresent()) {
            hitCounter.increment();
            return;
        }
        missCounter.increment();
    }

    private record LastRead(String json, CatalogResult catalog) {}
}
