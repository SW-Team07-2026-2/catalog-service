package com.indie.catalog.domain.album.repository;

import com.indie.catalog.domain.album.entity.AlbumEntity;
import com.indie.catalog.global.common.util.LikePattern;
import com.indie.catalog.global.common.util.ListFilters;
import com.indie.catalog.global.common.util.ListSort;
import com.indie.catalog.global.common.util.SourceHash;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static com.indie.catalog.domain.album.entity.QAlbumEntity.albumEntity;
import static com.indie.catalog.domain.artist.entity.QArtistEntity.artistEntity;
import static com.indie.catalog.domain.product.entity.QPhysicalAlbumEntity.physicalAlbumEntity;

/** AlbumRepository 구현 - 단건, 저장은 Spring Data, 목록, 해시 조회는 QueryDSL */
@Repository
public class AlbumRepositoryAdapter implements AlbumRepository {

    private final AlbumJpaRepository jpa;
    private final JPAQueryFactory query;

    public AlbumRepositoryAdapter(AlbumJpaRepository jpa, JPAQueryFactory query) {
        this.jpa = jpa;
        this.query = query;
    }

    @Override
    public Optional<AlbumEntity> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public List<AlbumEntity> findAllById(Iterable<Long> ids) {
        return jpa.findAllById(ids);
    }

    @Override
    public Optional<AlbumEntity> findBySourceAndExternalId(String source, String externalId) {
        return jpa.findBySourceAndExternalId(source, externalId);
    }

    @Override
    public List<AlbumEntity> findLatest(AlbumEntity.Type type, long offset, int limit) {
        return query.selectFrom(albumEntity)
                .where(type == null ? null : albumEntity.type.eq(type))
                .orderBy(albumEntity.releasedAt.desc().nullsLast(), albumEntity.id.desc())
                .offset(offset)
                .limit(limit)
                .fetch();
    }

    @Override
    public List<AlbumEntity> findByArtistId(Long artistId) {
        return query.selectFrom(albumEntity)
                .where(albumEntity.artistId.eq(artistId))
                .orderBy(albumEntity.releasedAt.desc().nullsLast(), albumEntity.id.desc())
                .fetch();
    }

    /** 실물 조건은 EXISTS 하나로 - 한 실물이 매체, 가격, 재고를 모두 맞아야 합니다 */
    @Override
    public List<AlbumEntity> search(Filter f, long offset, int limit) {
        BooleanExpression physical = ListFilters.physicalMatch(f.formats(), f.minPrice(), f.maxPrice(), f.excludeSoldOut());
        return query.selectFrom(albumEntity)
                .where(f.artistIds() == null || f.artistIds().isEmpty() ? null : albumEntity.artistId.in(f.artistIds()),
                        titleOrArtist(f.q()),
                        physical == null ? null : JPAExpressions.selectOne().from(physicalAlbumEntity)
                                .where(physicalAlbumEntity.albumId.eq(albumEntity.id), physical).exists())
                .orderBy(order(f))
                .offset(offset)
                .limit(limit)
                .fetch();
    }

    private static BooleanExpression titleOrArtist(String q) {
        if (q == null || q.isBlank()) return null;
        String pattern = LikePattern.contains(q);
        return albumEntity.title.lower().like(pattern, LikePattern.ESCAPE)
                .or(albumEntity.artistId.in(JPAExpressions.select(artistEntity.id).from(artistEntity)
                        .where(artistEntity.name.lower().like(pattern, LikePattern.ESCAPE))));
    }

    private static OrderSpecifier<?>[] order(Filter f) {
        OrderSpecifier<?> released = albumEntity.releasedAt.desc().nullsLast();
        if (f.sort() == ListSort.ARTIST_ORDER) {
            return new OrderSpecifier<?>[]{ListFilters.rank(albumEntity.artistId, f.artistIds()).asc(), released, albumEntity.id.desc()};
        }
        if (f.sort() == ListSort.UPDATED) return new OrderSpecifier<?>[]{albumEntity.updatedAt.desc(), albumEntity.id.desc()};
        return new OrderSpecifier<?>[]{released, albumEntity.id.desc()};
    }

    @Override
    public List<SourceHash> findHashes(String source, Collection<String> externalIds) {
        return query.select(Projections.constructor(SourceHash.class, albumEntity.externalId, albumEntity.sourceHash))
                .from(albumEntity)
                .where(albumEntity.source.eq(source), albumEntity.externalId.in(externalIds))
                .fetch();
    }

    @Override
    public AlbumEntity save(AlbumEntity album) {
        return jpa.save(album);
    }
}
