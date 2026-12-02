package com.indie.catalog.domain.album.service;

import com.indie.catalog.domain.album.dto.response.AlbumDetail;
import com.indie.catalog.domain.album.dto.response.AlbumItem;
import com.indie.catalog.domain.album.dto.response.AlbumSearchItem;
import com.indie.catalog.domain.album.dto.response.TrackItem;
import com.indie.catalog.domain.album.entity.AlbumEntity;
import com.indie.catalog.domain.album.repository.AlbumRepository;
import com.indie.catalog.domain.album.repository.TrackRepository;
import com.indie.catalog.domain.artist.entity.ArtistEntity;
import com.indie.catalog.domain.artist.repository.ArtistRepository;
import com.indie.catalog.domain.product.dto.response.PhysicalAlbumItem;
import com.indie.catalog.domain.product.entity.PhysicalFormat;
import com.indie.catalog.domain.product.service.ProductService;
import com.indie.catalog.global.common.exception.CommonErrorCode;
import com.indie.catalog.global.common.exception.GeneralException;
import com.indie.catalog.global.common.response.PageResult;
import com.indie.catalog.global.common.util.ListFilters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 앨범, 트랙 조회 (C4, C5) */
@Service
public class AlbumService {

    private final AlbumRepository albumRepository;
    private final TrackRepository trackRepository;
    private final ArtistRepository artistRepository;
    private final ProductService productService;

    public AlbumService(AlbumRepository albumRepository, TrackRepository trackRepository,
                        ArtistRepository artistRepository, ProductService productService) {
        this.albumRepository = albumRepository;
        this.trackRepository = trackRepository;
        this.artistRepository = artistRepository;
        this.productService = productService;
    }

    /**
     * 유형별 앨범 목록을 조회합니다.
     *
     * @param type 앨범 유형 필터
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @Transactional(readOnly = true)
    public PageResult<AlbumItem> list(AlbumEntity.Type type, int page, int size) {
        return PageResult.of(albumRepository.findLatest(type, (long) page * size, size + 1), page, size, this::albumItems);
    }

    /**
     * 앨범 상세와 트랙을 조회합니다.
     *
     * @param id 앨범 ID
     */
    @Transactional(readOnly = true)
    public AlbumDetail detail(long id) {
        AlbumEntity album = albumRepository.findById(id).orElseThrow(() -> new GeneralException(CommonErrorCode.NOT_FOUND));
        String artistName = artistRepository.findById(album.getArtistId()).map(ArtistEntity::getName).orElse(null);
        List<TrackItem> tracks = trackRepository.findByAlbumIdOrderByTrackNo(id).stream()
                .map(t -> new TrackItem(t.getId(), t.getTrackNo(), t.getTitle(), t.getGenres(), t.getTempo(), t.getMoods(),
                        t.getEmotions(), t.getStyles())).toList();
        return new AlbumDetail(album.getId(), album.getArtistId(), artistName, album.getTitle(), album.getType(),
                album.getGenres(), album.getReleasedAt(), album.getThumbnailUrl(), album.getDescription(), tracks,
                productService.physicalAlbumsOfAlbums(List.of(id)));
    }

    /**
     * 아티스트의 앨범 목록을 조회합니다.
     *
     * @param artistId 아티스트 ID
     */
    @Transactional(readOnly = true)
    public List<AlbumItem> albumsOfArtist(long artistId) {
        return albumItems(albumRepository.findByArtistId(artistId));
    }

    /**
     * 앨범 탭 전체 검색 - 조건에 맞는 앨범과 그 앨범의 피지컬 상품을 함께 조회합니다.
     *
     * @param formats 피지컬 앨범 매체 필터 목록
     * @param q 검색어
     * @param minPrice 상품 최저가의 하한(원)
     * @param maxPrice 상품 최저가의 상한(원), 150000 이상이면 상한 없음
     * @param excludeSoldOut 품절 상품 제외 여부
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @Transactional(readOnly = true)
    public PageResult<AlbumSearchItem> search(List<PhysicalFormat> formats, String q, Integer minPrice, Integer maxPrice,
                                              boolean excludeSoldOut, int page, int size) {
        ListFilters.checkPrice(minPrice, maxPrice);
        return search(new AlbumRepository.Filter(formats, List.of(), q, minPrice, maxPrice, excludeSoldOut, null), page, size);
    }

    /**
     * 검증을 마친 필터로 - 팔로우 탭
     *
     * @param filter 검증된 조회 필터
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @Transactional(readOnly = true)
    public PageResult<AlbumSearchItem> search(AlbumRepository.Filter filter, int page, int size) {
        return PageResult.of(albumRepository.search(filter, (long) page * size, size + 1), page, size, albums -> searchItems(albums, filter));
    }

    /** 붙는 피지컬은 검색과 같은 실물 조건으로 - 조건을 주면 맞는 것만 */
    private List<AlbumSearchItem> searchItems(List<AlbumEntity> albums, AlbumRepository.Filter f) {
        Map<Long, String> artistNames = artistNames(albums);
        Map<Long, List<PhysicalAlbumItem>> physicals = productService.physicalAlbumsOfAlbums(albums.stream().map(AlbumEntity::getId).toList(),
                        f.formats(), f.minPrice(), f.maxPrice(), f.excludeSoldOut())
                .stream().collect(Collectors.groupingBy(PhysicalAlbumItem::albumId));
        return albums.stream().map(a -> new AlbumSearchItem(a.getId(), a.getArtistId(), artistNames.get(a.getArtistId()), a.getTitle(),
                a.getType(), a.getGenres(), a.getReleasedAt(), a.getThumbnailUrl(), physicals.getOrDefault(a.getId(), List.of()))).toList();
    }

    private Map<Long, String> artistNames(List<AlbumEntity> albums) {
        return artistRepository.findAllById(albums.stream().map(AlbumEntity::getArtistId).distinct().toList())
                .stream().collect(Collectors.toMap(ArtistEntity::getId, ArtistEntity::getName));
    }

    private List<AlbumItem> albumItems(List<AlbumEntity> albums) {
        Map<Long, String> artistNames = artistNames(albums);
        return albums.stream().map(a -> new AlbumItem(a.getId(), a.getArtistId(), artistNames.get(a.getArtistId()),
                a.getTitle(), a.getType(), a.getGenres(), a.getReleasedAt(), a.getThumbnailUrl())).toList();
    }
}
