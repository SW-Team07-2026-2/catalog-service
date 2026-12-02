package com.indie.catalog.domain.product.service;

import com.indie.catalog.domain.album.entity.AlbumEntity;
import com.indie.catalog.domain.album.repository.AlbumRepository;
import com.indie.catalog.domain.artist.entity.ArtistEntity;
import com.indie.catalog.domain.artist.repository.ArtistRepository;
import com.indie.catalog.domain.product.dto.response.GoodsItem;
import com.indie.catalog.domain.product.dto.response.OptionView;
import com.indie.catalog.domain.product.dto.response.PhysicalAlbumItem;
import com.indie.catalog.domain.product.dto.response.ProductDetail;
import com.indie.catalog.domain.product.entity.GoodsCategory;
import com.indie.catalog.domain.product.entity.GoodsEntity;
import com.indie.catalog.domain.product.entity.OptionSize;
import com.indie.catalog.domain.product.entity.PhysicalAlbumEntity;
import com.indie.catalog.domain.product.entity.PhysicalFormat;
import com.indie.catalog.domain.product.entity.ProductEntity;
import com.indie.catalog.domain.product.entity.ProductOptionEntity;
import com.indie.catalog.domain.product.entity.StockEntity;
import com.indie.catalog.domain.product.entity.VinylColor;
import com.indie.catalog.domain.product.exception.ProductErrorCode;
import com.indie.catalog.domain.product.repository.GoodsRepository;
import com.indie.catalog.domain.product.repository.PhysicalAlbumRepository;
import com.indie.catalog.domain.product.repository.ProductOptionRepository;
import com.indie.catalog.domain.product.repository.ProductRepository;
import com.indie.catalog.domain.product.repository.StockRepository;
import com.indie.catalog.global.common.exception.CommonErrorCode;
import com.indie.catalog.global.common.exception.GeneralException;
import com.indie.catalog.global.common.response.PageResult;
import com.indie.catalog.global.common.util.ListFilters;
import com.indie.catalog.global.common.util.ListSort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 상품(피지컬 앨범, 굿즈), 옵션, 재고 조회와 옵션 입고 */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final PhysicalAlbumRepository physicalAlbumRepository;
    private final GoodsRepository goodsRepository;
    private final ProductOptionRepository optionRepository;
    private final StockRepository stockRepository;
    private final AlbumRepository albumRepository;
    private final ArtistRepository artistRepository;
    private final Clock clock;

    public ProductService(ProductRepository productRepository, PhysicalAlbumRepository physicalAlbumRepository,
                          GoodsRepository goodsRepository, ProductOptionRepository optionRepository,
                          StockRepository stockRepository, AlbumRepository albumRepository,
                          ArtistRepository artistRepository, Clock clock) {
        this.productRepository = productRepository;
        this.physicalAlbumRepository = physicalAlbumRepository;
        this.goodsRepository = goodsRepository;
        this.optionRepository = optionRepository;
        this.stockRepository = stockRepository;
        this.albumRepository = albumRepository;
        this.artistRepository = artistRepository;
        this.clock = clock;
    }

    /**
     * 상품 상세와 옵션별 가격, 재고를 DB에서 조회합니다.
     *
     * @param id 상품 ID
     */
    @Transactional(readOnly = true)
    public ProductDetail product(long id) {
        ProductEntity product = productRepository.findById(id).orElseThrow(() -> new GeneralException(CommonErrorCode.NOT_FOUND));
        return details(List.of(product)).get(0);
    }

    /**
     * 상품 상세를 일괄 조회합니다.
     *
     * @param ids 상품 ID 목록
     */
    @Transactional(readOnly = true)
    public List<ProductDetail> products(List<Long> ids) {
        return details(productRepository.findAllById(ids));
    }

    /**
     * C7 - 굿즈 목록 (최신 등록순)
     *
     * @param artistId 아티스트 ID
     * @param artistIds 대상 아티스트 ID 목록
     * @param categories 굿즈 품목 필터 목록
     * @param q 검색어
     * @param minPrice 상품 최저가의 하한(원)
     * @param maxPrice 상품 최저가의 상한(원), 150000 이상이면 상한 없음
     * @param excludeSoldOut 품절 상품 제외 여부
     * @param sort 목록 정렬 기준
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @Transactional(readOnly = true)
    public PageResult<GoodsItem> goods(Long artistId, List<Long> artistIds, List<GoodsCategory> categories, String q,
                                       Integer minPrice, Integer maxPrice, boolean excludeSoldOut, ListSort sort, int page, int size) {
        ListFilters.checkPrice(minPrice, maxPrice);
        return goods(new GoodsRepository.Filter(ListFilters.artistIds(artistId, artistIds, sort), categories, q, minPrice, maxPrice,
                        excludeSoldOut, sort),
                page, size);
    }

    /**
     * 검증을 마친 필터로 - 팔로우 탭
     *
     * @param filter 검증된 조회 필터
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @Transactional(readOnly = true)
    public PageResult<GoodsItem> goods(GoodsRepository.Filter filter, int page, int size) {
        return PageResult.of(goodsRepository.search(filter, (long) page * size, size + 1), page, size, this::goodsItems);
    }

    /**
     * 아티스트의 굿즈 목록을 조회합니다.
     *
     * @param artistId 아티스트 ID
     */
    @Transactional(readOnly = true)
    public List<GoodsItem> goodsOfArtist(long artistId) {
        return goodsItems(goodsRepository.findByArtistId(artistId));
    }

    /**
     * C6 - 피지컬 앨범 발매 목록 (발매일 기준, FR-CAT-12). 매체, 구간을 안 주면 전체
     *
     * @param formats 피지컬 앨범 매체 필터 목록
     * @param from 발매일 조회 시작일
     * @param to 발매일 조회 종료일
     * @param artistIds 대상 아티스트 ID 목록
     * @param q 검색어
     * @param minPrice 상품 최저가의 하한(원)
     * @param maxPrice 상품 최저가의 상한(원), 150000 이상이면 상한 없음
     * @param excludeSoldOut 품절 상품 제외 여부
     * @param sort 목록 정렬 기준
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @Transactional(readOnly = true)
    public PageResult<PhysicalAlbumItem> physicalAlbums(List<PhysicalFormat> formats, LocalDate from, LocalDate to, List<Long> artistIds,
                                                        String q, Integer minPrice, Integer maxPrice, boolean excludeSoldOut, ListSort sort,
                                                        int page, int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new GeneralException(CommonErrorCode.INVALID_REQUEST, "from 은 to 보다 이후일 수 없습니다");
        }
        ListFilters.checkPrice(minPrice, maxPrice);
        return physicalAlbums(new PhysicalAlbumRepository.Filter(formats, from, to, ListFilters.artistIds(artistIds, sort), q,
                minPrice, maxPrice, excludeSoldOut, sort), page, size);
    }

    /**
     * 검증을 마친 필터로 - 팔로우 탭
     *
     * @param filter 검증된 조회 필터
     * @param page 0부터 시작하는 페이지 번호
     * @param size 페이지당 조회 개수
     */
    @Transactional(readOnly = true)
    public PageResult<PhysicalAlbumItem> physicalAlbums(PhysicalAlbumRepository.Filter filter, int page, int size) {
        return PageResult.of(physicalAlbumRepository.search(filter, (long) page * size, size + 1), page, size,
                this::physicalAlbumItems);
    }

    /**
     * 앨범에 연결된 피지컬 상품을 조회합니다.
     *
     * @param albumIds 조회할 앨범 ID 목록
     */
    @Transactional(readOnly = true)
    public List<PhysicalAlbumItem> physicalAlbumsOfAlbums(Collection<Long> albumIds) {
        return albumIds.isEmpty() ? List.of() : physicalAlbumItems(physicalAlbumRepository.findByAlbumIdIn(albumIds));
    }

    /**
     * 앨범 검색 결과에 붙일 피지컬 상품 - 매체, 최저가 구간, 재고 조건에 맞는 것만, 조건이 없으면 전부
     *
     * @param albumIds 조회할 앨범 ID 목록
     * @param formats 피지컬 앨범 매체 필터 목록
     * @param minPrice 상품 최저가의 하한(원)
     * @param maxPrice 상품 최저가의 상한(원), 150000 이상이면 상한 없음
     * @param excludeSoldOut 품절 상품 제외 여부
     */
    @Transactional(readOnly = true)
    public List<PhysicalAlbumItem> physicalAlbumsOfAlbums(Collection<Long> albumIds, List<PhysicalFormat> formats, Integer minPrice,
                                                          Integer maxPrice, boolean excludeSoldOut) {
        return albumIds.isEmpty() ? List.of()
                : physicalAlbumItems(physicalAlbumRepository.findByAlbumIdIn(albumIds, formats, minPrice, maxPrice, excludeSoldOut));
    }

    /**
     * 옵션 id -> (옵션, 상품) - 장바구니, 주문이 옵션에서 상품으로 거슬러 올라갈 때. 없는 옵션은 맵에 없습니다
     *
     * @param optionIds 조회할 옵션 ID 목록
     */
    @Transactional(readOnly = true)
    public Map<Long, Sellable> sellables(Collection<Long> optionIds) {
        List<ProductOptionEntity> options = optionRepository.findAllById(optionIds);
        Map<Long, ProductEntity> products = productRepository.findAllById(
                        options.stream().map(ProductOptionEntity::getProductId).distinct().toList())
                .stream().collect(Collectors.toMap(ProductEntity::getId, Function.identity()));
        return options.stream().collect(Collectors.toMap(ProductOptionEntity::getId,
                o -> new Sellable(o, products.get(o.getProductId()))));
    }

    /**
     * 상품 옵션을 추가하거나 갱신합니다. ID가 없으면 이름으로 찾고 요청에 없는 옵션은 유지합니다.
     * 재고 수량은 절대값으로 적용하며 null이면 유지합니다. 새 옵션은 재고 행도 생성합니다.
     *
     * @param productId 상품 ID
     * @param format 피지컬 앨범 매체, 굿즈는 null
     * @param inputs 추가하거나 갱신할 옵션 목록
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OptionsResult upsertOptions(long productId, PhysicalFormat format, List<OptionInput> inputs) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Map<String, ProductOptionEntity> byName = optionRepository.findByProductIdOrderById(productId).stream()
                .collect(Collectors.toMap(ProductOptionEntity::getName, Function.identity()));
        if (inputs.stream().map(OptionInput::name).distinct().count() != inputs.size()) {
            throw new GeneralException(CommonErrorCode.INVALID_REQUEST, "옵션 이름이 중복됩니다");
        }
        boolean changed = false;
        List<ProductOptionEntity> created = new ArrayList<>();
        Map<Long, ProductOptionEntity> byId = byName.values().stream()
                .collect(Collectors.toMap(ProductOptionEntity::getId, Function.identity()));
        Set<String> freed = new HashSet<>();
        for (OptionInput input : inputs) {
            OptionRule.check(format, input.name(), input.vinylColor(), input.size());
            ProductOptionEntity option = byName.get(input.name());
            if (input.id() != null) {
                ProductOptionEntity target = byId.get(input.id());
                if (target == null) throw new GeneralException(ProductErrorCode.OPTION_NOT_FOUND);
                if (option != null && option != target) {
                    throw new GeneralException(CommonErrorCode.INVALID_REQUEST, "옵션 이름 '" + input.name() + "' 이 이미 있습니다");
                }
                if (option == null) {
                    freed.add(target.getName());
                    byName.remove(target.getName());
                    target.rename(input.name());
                    byName.put(input.name(), target);
                    changed = true;
                }
                option = target;
            }
            boolean isNew = option == null;
            if (isNew && freed.contains(input.name())) {   // INSERT 가 이름 변경(UPDATE)보다 먼저 나가 UNIQUE 에 걸립니다
                throw new GeneralException(CommonErrorCode.INVALID_REQUEST, "같은 요청에서 바꾼 옵션 이름 '" + input.name() + "' 은 다시 쓸 수 없습니다");
            }
            if (isNew && input.price() == null) {
                throw new GeneralException(CommonErrorCode.INVALID_REQUEST, "새 옵션 '" + input.name() + "' 의 판매가가 필요합니다");
            }
            if (isNew) option = new ProductOptionEntity(productId, input.name(), now);
            changed |= option.apply(input.vinylColor(), input.size(), input.price() == null ? option.getPrice() : input.price()) || isNew;
            option = optionRepository.save(option);
            if (isNew) {
                created.add(option);
                stockRepository.save(new StockEntity(option.getId(), input.qty() == null ? 0 : input.qty(), now));
            } else if (input.qty() != null) {
                // 수량을 덮어쓰는 동안 주문 차감과 엇갈리지 않게 잠급니다
                stockRepository.findForUpdate(option.getId()).orElseThrow().restockTo(input.qty(), now);
            }
        }
        return new OptionsResult(changed, created);
    }

    private List<ProductDetail> details(List<ProductEntity> products) {
        if (products.isEmpty()) return List.of();
        Map<Long, List<ProductOptionEntity>> options = optionsOf(products);
        Map<Long, StockEntity> stocks = stockRepository.findAllById(
                        options.values().stream().flatMap(List::stream).map(ProductOptionEntity::getId).toList())
                .stream().collect(Collectors.toMap(StockEntity::getOptionId, Function.identity()));
        Map<Long, AlbumEntity> albums = albumsOf(products);
        Map<Long, String> artistNames = artistNames(products, albums);
        return products.stream().map(p -> {
            List<OptionView> views = options.getOrDefault(p.getId(), List.of()).stream()
                    .map(o -> optionView(o, Optional.ofNullable(stocks.get(o.getId())))).toList();
            if (p instanceof PhysicalAlbumEntity pa) {
                AlbumEntity album = albums.get(pa.getAlbumId());
                return new ProductDetail(pa.getId(), pa.getProductType(), pa.getName(), pa.getThumbnailUrl(),
                        album.getArtistId(), artistNames.get(album.getArtistId()), album.getId(), album.getTitle(),
                        pa.getFormat(), pa.getReleasedAt(), null, pa.getDescription(), views);
            }
            GoodsEntity goods = (GoodsEntity) p;
            return new ProductDetail(goods.getId(), goods.getProductType(), goods.getName(), goods.getThumbnailUrl(),
                    goods.getArtistId(), artistNames.get(goods.getArtistId()), null, null,
                    null, null, goods.getCategory(), goods.getDescription(), views);
        }).toList();
    }

    private List<GoodsItem> goodsItems(List<GoodsEntity> goods) {
        Map<Long, String> artistNames = artistNames(goods, Map.of());
        Map<Long, ListInfo> infos = listInfos(goods);
        return goods.stream().map(g -> {
            ListInfo info = infos.getOrDefault(g.getId(), ListInfo.NO_OPTIONS);
            return new GoodsItem(g.getId(), g.getArtistId(), artistNames.get(g.getArtistId()), g.getName(),
                    g.getCategory(), g.getThumbnailUrl(), info.minPrice(), info.soldOut());
        }).toList();
    }

    private List<PhysicalAlbumItem> physicalAlbumItems(List<PhysicalAlbumEntity> physicalAlbums) {
        Map<Long, AlbumEntity> albums = albumsOf(physicalAlbums);
        Map<Long, String> artistNames = artistNames(physicalAlbums, albums);
        Map<Long, ListInfo> infos = listInfos(physicalAlbums);
        return physicalAlbums.stream().map(pa -> {
            AlbumEntity album = albums.get(pa.getAlbumId());
            ListInfo info = infos.getOrDefault(pa.getId(), ListInfo.NO_OPTIONS);
            return new PhysicalAlbumItem(pa.getId(), album.getId(), album.getTitle(), album.getArtistId(),
                    artistNames.get(album.getArtistId()), pa.getFormat(), pa.getName(), pa.getReleasedAt(),
                    pa.getThumbnailUrl(), info.minPrice(), info.soldOut());
        }).toList();
    }

    private Map<Long, List<ProductOptionEntity>> optionsOf(List<? extends ProductEntity> products) {
        if (products.isEmpty()) return Map.of();
        return optionRepository.findByProductIdInOrderById(products.stream().map(ProductEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(ProductOptionEntity::getProductId));
    }

    /** 목록 항목의 최저가, 품절 - 옵션, 재고를 한 번씩만 읽습니다. 품절 기준은 상세의 OptionView.soldOut(재고 0)과 같습니다 */
    private Map<Long, ListInfo> listInfos(List<? extends ProductEntity> products) {
        Map<Long, List<ProductOptionEntity>> options = optionsOf(products);
        if (options.isEmpty()) return Map.of();
        Set<Long> inStock = new HashSet<>();
        stockRepository.findAllById(options.values().stream().flatMap(List::stream).map(ProductOptionEntity::getId).toList())
                .forEach(s -> { if (s.getQty() > 0) inStock.add(s.getOptionId()); });
        Map<Long, ListInfo> infos = new HashMap<>();
        options.forEach((productId, opts) -> infos.put(productId, new ListInfo(
                opts.stream().mapToInt(ProductOptionEntity::getPrice).min().orElseThrow(),
                opts.stream().noneMatch(o -> inStock.contains(o.getId())))));
        return infos;
    }

    /** 옵션이 없으면 최저가 없음, 살 수 있는 옵션이 없으니 품절 */
    private record ListInfo(Integer minPrice, boolean soldOut) {
        static final ListInfo NO_OPTIONS = new ListInfo(null, true);
    }

    /** 피지컬 앨범이 가리키는 앨범 - albumId -> 앨범 */
    private Map<Long, AlbumEntity> albumsOf(List<? extends ProductEntity> products) {
        List<Long> albumIds = products.stream().filter(PhysicalAlbumEntity.class::isInstance)
                .map(p -> ((PhysicalAlbumEntity) p).getAlbumId()).distinct().toList();
        if (albumIds.isEmpty()) return Map.of();
        return albumRepository.findAllById(albumIds).stream().collect(Collectors.toMap(AlbumEntity::getId, Function.identity()));
    }

    /** 굿즈는 아티스트를 바로, 피지컬 앨범은 앨범을 거쳐 - artistId -> 이름 */
    private Map<Long, String> artistNames(List<? extends ProductEntity> products, Map<Long, AlbumEntity> albums) {
        List<Long> artistIds = products.stream()
                .map(p -> p instanceof GoodsEntity g ? g.getArtistId() : albums.get(((PhysicalAlbumEntity) p).getAlbumId()).getArtistId())
                .distinct().toList();
        return artistRepository.findAllById(artistIds).stream().collect(Collectors.toMap(ArtistEntity::getId, ArtistEntity::getName));
    }

    private static OptionView optionView(ProductOptionEntity o, Optional<StockEntity> stock) {
        int qty = stock.map(StockEntity::getQty).orElse(0);
        return new OptionView(o.getId(), o.getName(), o.getVinylColor(), o.getSize(), o.getPrice(), qty, qty == 0,
                stock.map(StockEntity::getUpdatedAt).orElse(null));
    }

    public record Sellable(ProductOptionEntity option, ProductEntity product) {}

    /** id - 관리자가 기존 옵션을 가리킬 때만 (수집은 null, 이름이 식별자) */
    /** price null - 기존 옵션은 판매가 그대로, 새 옵션이면 거절 (수집 적재만 null 을 보냄) */
    public record OptionInput(Long id, String name, VinylColor vinylColor, OptionSize size, Integer price, Integer qty) {}

    /** created - 이번에 새로 생긴 옵션 (피지컬 앨범 발매 알림에 싣습니다) */
    public record OptionsResult(boolean changed, List<ProductOptionEntity> created) {}
}
