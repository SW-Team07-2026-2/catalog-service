package com.indie.catalog.domain.album.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.indie.catalog.domain.album.dto.response.AlbumSearchItem;
import com.indie.catalog.domain.product.entity.PhysicalFormat;
import com.indie.catalog.global.common.response.PageResult;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * 공개 앨범 검색 응답을 Pod 메모리에 3초간 캐시합니다 (PublicProductCache 와 같은 기준).
 * 붙는 피지컬의 가격, 품절 표시는 최대 3초 늦을 수 있고 주문 시 재고는 다시 확인합니다.
 */
@Component
public class PublicAlbumCache {

    static final Duration TTL = Duration.ofSeconds(3);

    private final AlbumService albumService;
    private final Cache<Search, PageResult<AlbumSearchItem>> searches = Caffeine.newBuilder().expireAfterWrite(TTL).maximumSize(1000).build();

    public PublicAlbumCache(AlbumService albumService) {
        this.albumService = albumService;
    }

    /**
     * 전체 검색 탭 - 앨범 (신보순)
     *
     * @param format 피지컬 앨범 매체 필터 목록
     * @param q 검색어
     * @param minPrice 상품 최저가의 하한(원)
     * @param maxPrice 상품 최저가의 상한(원), 150000 이상이면 상한 없음
     * @param excludeSoldOut 품절 상품 제외 여부
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    public PageResult<AlbumSearchItem> search(List<PhysicalFormat> format, String q, Integer minPrice, Integer maxPrice,
                                              boolean excludeSoldOut, int page, int size) {
        return searches.get(new Search(format == null ? null : List.copyOf(format), q, minPrice, maxPrice, excludeSoldOut, page, size),
                k -> albumService.search(format, q, minPrice, maxPrice, excludeSoldOut, page, size));
    }

    /** 매체 칩은 고른 순서대로 키에 - 순서가 다르면 다른 키일 뿐 결과는 같습니다 */
    private record Search(List<PhysicalFormat> formats, String q, Integer minPrice, Integer maxPrice, boolean excludeSoldOut,
                          int page, int size) {}
}
