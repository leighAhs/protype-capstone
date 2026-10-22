package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryPurchaseOrderReturn;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InventoryPurchaseOrderReturnRepository
    extends JpaRepository<InventoryPurchaseOrderReturn, Integer> {
  Optional<InventoryPurchaseOrderReturn> findByIdempotencyKey(String idempotencyKey);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select purchaseOrderReturn from InventoryPurchaseOrderReturn purchaseOrderReturn "
      + "where purchaseOrderReturn.idempotencyKey = :key")
  Optional<InventoryPurchaseOrderReturn> findByIdempotencyKeyForUpdate(@Param("key") String key);
}
