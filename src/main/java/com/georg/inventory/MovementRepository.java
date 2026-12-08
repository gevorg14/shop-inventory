package com.georg.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import java.util.List;

public interface MovementRepository extends JpaRepository<Movement, Long> {
    @Query("""
        select m from Movement m where (:type is null or m.type = :type)
        and (lower(m.productName) like lower(concat('%', :q, '%'))
          or lower(m.sku) like lower(concat('%', :q, '%')))
        """)
    Page<Movement> search(String q, Movement.Type type, Pageable pageable);
    List<Movement> findTop8ByOrderByIdDesc();
}
