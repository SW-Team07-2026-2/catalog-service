package com.indie.catalog.domain.artist.dto.response;

import com.indie.catalog.domain.artist.entity.ArtistComposition;
import com.indie.catalog.domain.artist.entity.ArtistGender;
import com.indie.catalog.domain.artist.entity.Genre;

import java.util.List;

/** gender, composition 은 모르면 null */
public record ArtistItem(long id, String name, List<Genre> genres, Integer debutYear, String profileUrl,
                         ArtistGender gender, ArtistComposition composition) {}
