package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryProduct;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;

@Repository
public interface InventoryProductRepository extends JpaRepository<InventoryProduct, Integer> {
  boolean existsBySkuIgnoreCase(String sku);
  boolean existsBySkuIgnoreCaseAndIdNot(String sku, Integer id);

  Optional<InventoryProduct> findByNameIgnoreCase(String name);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select product from InventoryProduct product where product.id = :id")
  Optional<InventoryProduct> findByIdForUpdate(@Param("id") Integer id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select product from InventoryProduct product where lower(product.sku) = lower(:sku)")
  Optional<InventoryProduct> findBySkuIgnoreCaseForUpdate(@Param("sku") String sku);
}
