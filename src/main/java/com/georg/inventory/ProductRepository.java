package com.georg.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findLockedById(Long id);

    boolean existsBySku(String sku);
    boolean existsByBarcode(String barcode);
    Optional<Product> findBySku(String sku);

    @Query("""
        select p from Product p where p.active = :active
        and (:category = '' or p.category = :category)
        and (:low = false or p.quantity <= p.minStock)
        and (lower(p.name) like lower(concat('%', :q, '%'))
          or lower(p.sku) like lower(concat('%', :q, '%'))
          or lower(coalesce(p.barcode, '')) like lower(concat('%', :q, '%')))
        """)
    Page<Product> search(String q, String category, boolean low, boolean active, Pageable pageable);

    @Query("select distinct p.category from Product p where p.active = true order by p.category")
    List<String> categories();
    List<Product> findByActiveTrueOrderByNameAsc();
    @Query("select p from Product p where p.active = true and p.quantity <= p.minStock order by p.quantity, p.name")
    List<Product> lowStock(Pageable pageable);
    long countByActiveTrue();
    @Query("select count(p) from Product p where p.active = true and p.quantity <= p.minStock")
    long countLowStock();
    @Query("select coalesce(sum(p.quantity), 0) from Product p where p.active = true")
    long totalUnits();
    @Query("select coalesce(sum(p.purchasePrice * p.quantity), 0) from Product p where p.active = true")
    BigDecimal stockValue();
}
