package com.symphonia.catalog.application.service;

import com.symphonia.catalog.application.cache.CatalogCache;
import com.symphonia.catalog.application.dto.query.CatalogQuery;
import com.symphonia.catalog.application.dto.result.CatalogResult;
import com.symphonia.catalog.application.usecase.GetCatalogUseCase;
import com.symphonia.catalog.application.usecase.RefreshCatalogCacheUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 캐시를 읽는 동안 DB 커넥션을 잡지 않도록 트랜잭션을 두지 않는다. DB는 캐시를 채우는 UseCase가 자기 트랜잭션에서 읽는다.
@Service
@RequiredArgsConstructor
public class GetCatalogService implements GetCatalogUseCase {
    private final CatalogCache catalogCache;
    private final RefreshCatalogCacheUseCase refreshCatalogCacheUseCase;

    // 전체 카탈로그를 캐시에서 읽고, 없으면 DB에서 읽어 캐시에 채운다(Cache-Aside).
    // 도수 상한은 읽은 카탈로그에서 메모리로 거른다. 상한마다 캐시 키를 나누지 않는다.
    @Override
    public CatalogResult get(CatalogQuery query) {
        return catalogCache
                .find()
                .orElseGet(refreshCatalogCacheUseCase::refresh)
                .filterByMaxAbv(query.maxAbv());
    }
}
