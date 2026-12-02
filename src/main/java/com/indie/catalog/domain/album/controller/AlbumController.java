package com.indie.catalog.domain.album.controller;

import com.indie.catalog.domain.album.dto.response.AlbumDetail;
import com.indie.catalog.domain.album.dto.response.AlbumItem;
import com.indie.catalog.domain.album.dto.response.AlbumSearchItem;
import com.indie.catalog.domain.album.entity.AlbumEntity;
import com.indie.catalog.domain.album.service.AlbumService;
import com.indie.catalog.domain.album.service.PublicAlbumCache;
import com.indie.catalog.domain.product.entity.PhysicalFormat;
import com.indie.catalog.global.auth.CurrentUserArgumentResolver;
import com.indie.catalog.global.common.response.ApiResponse;
import com.indie.catalog.global.common.response.PageResult;
import com.indie.catalog.global.common.util.PageSize;
import com.indie.catalog.global.event.UserMetrics;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 프론트 -> Gateway -> Catalog AlbumService의 앨범과 트랙 조회 API.
 * 앨범 탭 검색은 앨범에 그 앨범의 피지컬 상품을 붙여 주고, 로그인한 회원의 검색어는 메트릭으로 기록합니다.
 */
@RestController
public class AlbumController {

    private final AlbumService albumService;
    private final PublicAlbumCache publicCache;
    private final PageSize pageSize;
    private final UserMetrics userMetrics;

    public AlbumController(AlbumService albumService, PublicAlbumCache publicCache, PageSize pageSize, UserMetrics userMetrics) {
        this.albumService = albumService;
        this.publicCache = publicCache;
        this.pageSize = pageSize;
        this.userMetrics = userMetrics;
    }

    /**
     * 유형별 앨범 목록을 조회합니다.
     *
     * @param type 앨범 유형 필터
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @GetMapping("/api/catalog/albums")
    public ApiResponse<PageResult<AlbumItem>> list(@RequestParam(required = false) AlbumEntity.Type type,
                                                   @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                                   @RequestParam(required = false) Integer size) {
        return ApiResponse.onSuccess(albumService.list(type, page, pageSize.resolve(size)));
    }

    /**
     * 앨범 상세와 트랙을 조회합니다.
     *
     * @param albumId 앨범 ID
     */
    @GetMapping("/api/catalog/albums/{albumId}")
    public ApiResponse<AlbumDetail> detail(@PathVariable @Positive long albumId) {
        return ApiResponse.onSuccess(albumService.detail(albumId));
    }

    /**
     * 앨범 탭 전체 검색 - 조건에 맞는 앨범과 그 앨범의 피지컬 상품을 반환하고 회원 검색어를 기록합니다.
     * 실물 조건(format, minPrice, maxPrice, excludeSoldOut)을 주면 맞는 피지컬이 있는 앨범만 나오고, 붙는 피지컬도 맞는 것만입니다.
     * 실물 조건이 없으면 피지컬이 없는 앨범도 나옵니다.
     *
     * @param q 검색어 (앨범 제목, 아티스트 이름)
     * @param format 피지컬 앨범 매체 필터 목록
     * @param minPrice 상품 최저가의 하한(원)
     * @param maxPrice 상품 최저가의 상한(원), 150000 이상이면 상한 없음
     * @param excludeSoldOut 품절 상품 제외 여부
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     * @param userId 조회하거나 처리할 회원 ID
     */
    @GetMapping("/api/catalog/search/albums")
    public ApiResponse<PageResult<AlbumSearchItem>> search(@RequestParam(required = false) @Size(max = 100) String q,
                                                           @RequestParam(required = false) List<PhysicalFormat> format,
                                                           @RequestParam(required = false) @PositiveOrZero Integer minPrice,
                                                           @RequestParam(required = false) @PositiveOrZero Integer maxPrice,
                                                           @RequestParam(defaultValue = "false") boolean excludeSoldOut,
                                                           @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                                           @RequestParam(required = false) Integer size,
                                                           @RequestHeader(value = CurrentUserArgumentResolver.HEADER, required = false) Long userId) {
        PageResult<AlbumSearchItem> result = publicCache.search(format, q, minPrice, maxPrice, excludeSoldOut, page,
                pageSize.resolve(size));   // Pod 캐시 3초 (PublicAlbumCache)
        userMetrics.searched(userId, "ALBUM", q, page);
        return ApiResponse.onSuccess(result);
    }
}
