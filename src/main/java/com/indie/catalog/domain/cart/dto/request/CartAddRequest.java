package com.indie.catalog.domain.cart.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 더할 수량 - 이미 담긴 수량에 더합니다. 더한 수량은 옵션당 상한(app.order.max-qty)과 재고 안이어야 합니다 */
public record CartAddRequest(@NotNull @Positive Integer qty) {}
