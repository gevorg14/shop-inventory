package com.georg.inventory;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, unique = true, length = 40)
    String sku;
    @Column(nullable = false, length = 120)
    String name;
    @Column(nullable = false, length = 60)
    String category;
    @Column(unique = true, length = 40)
    String barcode;
    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal purchasePrice;
    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal salePrice;
    @Column(nullable = false)
    int quantity;
    @Column(nullable = false)
    int minStock;
    @Column(nullable = false)
    boolean active = true;

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getBarcode() { return barcode; }
    public BigDecimal getPurchasePrice() { return purchasePrice; }
    public BigDecimal getSalePrice() { return salePrice; }
    public int getQuantity() { return quantity; }
    public int getMinStock() { return minStock; }
    public boolean isActive() { return active; }
    public boolean isLowStock() { return quantity <= minStock; }
}
