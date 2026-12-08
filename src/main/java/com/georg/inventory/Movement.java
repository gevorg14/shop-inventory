package com.georg.inventory;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "movements")
public class Movement {
    public enum Type { RECEIPT, SALE, RETURN, WRITE_OFF, ADJUSTMENT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    Product product;
    @Column(nullable = false, length = 40)
    String sku;
    @Column(nullable = false, length = 120)
    String productName;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    Type type;
    @Column(nullable = false)
    int quantity;
    @Column(nullable = false)
    int balanceAfter;
    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal unitPrice;
    @Column(nullable = false, length = 240)
    String note;
    @Column(nullable = false, length = 40)
    String createdBy;
    @Column(nullable = false)
    Instant createdAt;

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getProductName() { return productName; }
    public Type getType() { return type; }
    public int getQuantity() { return quantity; }
    public int getBalanceAfter() { return balanceAfter; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public String getNote() { return note; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public String getLabel() {
        return switch (type) {
            case RECEIPT -> "Receipt";
            case SALE -> "Sale";
            case RETURN -> "Return";
            case WRITE_OFF -> "Write-off";
            case ADJUSTMENT -> "Stock count";
        };
    }
}
