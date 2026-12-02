package com.indie.catalog.domain.album.dto.response;

import com.indie.catalog.domain.album.entity.AlbumEntity;
import com.indie.catalog.domain.artist.entity.Genre;
import com.indie.catalog.domain.product.dto.response.PhysicalAlbumItem;

import java.time.LocalDate;
import java.util.List;

/**
 * 앨범 탭 목록 항목 - 앨범과 그 앨범의 피지컬 상품. physicalAlbums 는 검색의 실물 조건에 맞는 것만이고, 실물이 없거나 맞는 것이 없으면 빈 목록
 */
public record AlbumSearchItem(long id, long artistId, String artistName, String title, AlbumEntity.Type type, List<Genre> genres,
                              LocalDate releasedAt, String thumbnailUrl, List<PhysicalAlbumItem> physicalAlbums) {}
