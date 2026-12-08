package com.georg.inventory;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public class Forms {
    public record ProductForm(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{1,40}") String sku,
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 60) String category,
        @Pattern(regexp = "[A-Za-z0-9._-]{0,40}") String barcode,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal salePrice,
        @NotNull @Min(0) @Max(1000000) Integer minStock
    ) {
        public static ProductForm empty() {
            return new ProductForm("", "", "", "", BigDecimal.ZERO, BigDecimal.ZERO, 5);
        }
        public static ProductForm from(Product p) {
            return new ProductForm(p.sku, p.name, p.category, p.barcode,
                    p.purchasePrice, p.salePrice, p.minStock);
        }
    }

    public record MovementForm(
        @NotNull Long productId,
        @NotNull Movement.Type type,
        @NotNull @Min(0) @Max(1000000) Integer quantity,
        @Size(max = 240) String note
    ) {}

    public record UserForm(
        @NotBlank @Pattern(regexp = "[a-zA-Z0-9._-]{3,40}") String username,
        @NotBlank @Size(min = 10, max = 64) String password,
        @NotBlank String role
    ) {}
}
