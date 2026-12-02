package com.indie.catalog.domain.album.repository;

import com.indie.catalog.domain.album.entity.AlbumEntity;
import com.indie.catalog.domain.product.entity.PhysicalFormat;
import com.indie.catalog.global.common.util.ListSort;
import com.indie.catalog.global.common.util.SourceHash;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 앨범 저장소 포트 - 구현은 AlbumRepositoryAdapter */
public interface AlbumRepository {

    Optional<AlbumEntity> findById(Long id);

    List<AlbumEntity> findAllById(Iterable<Long> ids);

    Optional<AlbumEntity> findBySourceAndExternalId(String source, String externalId);

    /** 신보순 - 발매일 없는 항목은 뒤로. type 은 선택(null) */
    List<AlbumEntity> findLatest(AlbumEntity.Type type, long offset, int limit);

    /** 한 아티스트의 앨범 - 신보순 */
    List<AlbumEntity> findByArtistId(Long artistId);

    /** 앨범 탭 검색 - 조건은 모두 선택(null, 빈 목록). sort 없으면 신보순, 발매일 없는 항목은 뒤로 */
    List<AlbumEntity> search(Filter filter, long offset, int limit);

    List<SourceHash> findHashes(String source, Collection<String> externalIds);

    AlbumEntity save(AlbumEntity album);

    /** artistIds 는 하나라도 맞으면, q 는 앨범 제목, 아티스트 이름. 실물 조건(formats, 가격, excludeSoldOut)은 맞는 실물이 하나라도 있는 앨범만 */
    record Filter(List<PhysicalFormat> formats, List<Long> artistIds, String q, Integer minPrice, Integer maxPrice,
                  boolean excludeSoldOut, ListSort sort) {}
}
