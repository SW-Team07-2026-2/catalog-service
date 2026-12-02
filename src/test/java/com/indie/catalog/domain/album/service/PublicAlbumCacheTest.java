package com.indie.catalog.domain.album.service;

import com.indie.catalog.domain.album.dto.response.AlbumSearchItem;
import com.indie.catalog.domain.product.entity.PhysicalFormat;
import com.indie.catalog.global.common.response.PageResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 공개 앨범 검색 Pod 캐시 - 같은 조건은 3초 안에 한 번만 DB 로, 다른 조건은 따로 */
class PublicAlbumCacheTest {

    private final AlbumService service = mock(AlbumService.class);
    private final PublicAlbumCache cache = new PublicAlbumCache(service);

    @Test
    void searchIsCachedPerCondition() {
        PageResult<AlbumSearchItem> page = new PageResult<>(List.of(), 0, 20, false);
        when(service.search(any(), any(), any(), any(), anyBoolean(), anyInt(), anyInt())).thenReturn(page);

        cache.search(null, null, null, null, false, 0, 20);
        cache.search(null, null, null, null, false, 0, 20);                         // 같은 조건 - 캐시
        cache.search(null, null, null, null, false, 1, 20);                         // 다음 페이지 - 따로
        cache.search(List.of(PhysicalFormat.LP), null, null, null, false, 0, 20);   // 매체 - 따로
        cache.search(null, "우즈", null, null, false, 0, 20);                       // 검색어 - 따로

        verify(service, times(1)).search(isNull(), isNull(), isNull(), isNull(), eq(false), eq(0), eq(20));
        verify(service, times(1)).search(isNull(), isNull(), isNull(), isNull(), eq(false), eq(1), eq(20));
        verify(service, times(1)).search(eq(List.of(PhysicalFormat.LP)), isNull(), isNull(), isNull(), eq(false), eq(0), eq(20));
        verify(service, times(1)).search(isNull(), anyString(), isNull(), isNull(), eq(false), eq(0), eq(20));
    }
}
