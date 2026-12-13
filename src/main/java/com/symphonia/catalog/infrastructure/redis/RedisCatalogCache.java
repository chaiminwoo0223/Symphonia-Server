package com.symphonia.catalog.infrastructure.redis;

import com.symphonia.catalog.application.cache.CatalogCache;
import com.symphonia.catalog.application.dto.result.CatalogResult;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// 키 이름의 v3은 값의 형식 버전이다. CatalogResult의 필드를 바꾸면 옛 값이 빈 값으로 읽혀도 오류가 나지 않으므로 버전을 올린다.
// 만료 시간은 마이그레이션처럼 적재 러너를 거치지 않는 변경이 캐시에 영구히 남지 않게 하는 안전망이다.
// 조회 결과는 symphonia.catalog.cache.lookups의 result 라벨(hit, miss, error)로 센다.
// 캐시를 읽지 못한 요청은 DB로 가므로 error 비율이 오르면 Redis부터 본다.
// 첫 조회가 생기기 전에도 지표가 0으로 보이도록 카운터는 시작할 때 모두 등록한다.
@Slf4j
@Component
public class RedisCatalogCache implements CatalogCache {
    private static final String KEY = "catalog:v3";
    private static final String VERSION_FIELD = "version";
    private static final String CATALOG_FIELD = "catalog";
    private static final Duration TTL = Duration.ofHours(24);
    // 버전, 값, 만료 시간을 한 번에 써서 읽는 쪽이 서로 다른 시점의 버전과 값을 보지 않게 한다.
    private static final RedisScript<Long> PUT_SCRIPT =
            RedisScript.of(
                    "redis.call('HSET', KEYS[1], ARGV[1], ARGV[2], ARGV[3], ARGV[4]) "
                            + "return redis.call('EXPIRE', KEYS[1], ARGV[5])",
                    Long.class);

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;
    private final Counter hitCounter;
    private final Counter missCounter;
    private final Counter errorCounter;
    // 직전에 읽은 값이다. 버전이 같으면 값을 다시 받지 않고, 요청들이 같은 객체를 함께 읽는다.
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
            Optional<CatalogResult> catalog = read();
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
            String json = jsonMapper.writeValueAsString(catalog);
            redisTemplate.execute(
                    PUT_SCRIPT,
                    List.of(KEY),
                    VERSION_FIELD,
                    versionOf(json),
                    CATALOG_FIELD,
                    json,
                    String.valueOf(TTL.toSeconds()));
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

    // 버전이 직전에 읽은 것과 같으면 값을 받지 않는다. 다르거나 처음이면 다시 읽는다.
    private Optional<CatalogResult> read() {
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();

        return Optional.ofNullable(lastRead)
                .filter(last -> last.version().equals(hash.get(KEY, VERSION_FIELD)))
                .map(LastRead::catalog)
                .or(() -> reload(hash));
    }

    // 버전과 값을 한 명령으로 함께 읽는다. 값이 JSON null이면 map이 빈 Optional로 만든다.
    private Optional<CatalogResult> reload(HashOperations<String, String, String> hash) {
        List<String> fields = hash.multiGet(KEY, List.of(VERSION_FIELD, CATALOG_FIELD));
        String version = fields.get(0);

        return Optional.ofNullable(fields.get(1))
                .map(json -> jsonMapper.readValue(json, CatalogResult.class))
                .map(catalog -> remember(version, catalog));
    }

    // 버전이 없는 값은 다음 조회에서 비교할 수 없어 기억하지 않는다.
    private CatalogResult remember(String version, CatalogResult catalog) {
        Optional.ofNullable(version)
                .ifPresent(present -> lastRead = new LastRead(present, catalog));

        return catalog;
    }

    private void countLookup(Optional<CatalogResult> catalog) {
        catalog.ifPresentOrElse(_ -> hitCounter.increment(), missCounter::increment);
    }

    // 버전은 내용의 해시다. 같은 프로세스가 같은 내용을 다시 저장하면 버전이 같아, 읽는 쪽이 값을 다시 받지 않는다.
    private static String versionOf(String json) {
        return DigestUtils.md5DigestAsHex(json.getBytes(StandardCharsets.UTF_8));
    }

    private record LastRead(String version, CatalogResult catalog) {}
}
