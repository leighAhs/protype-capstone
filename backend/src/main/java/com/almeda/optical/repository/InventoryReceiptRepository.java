package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryReceipt;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InventoryReceiptRepository extends JpaRepository<InventoryReceipt, Integer> {
  Optional<InventoryReceipt> findByIdempotencyKey(String idempotencyKey);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select receipt from InventoryReceipt receipt where receipt.idempotencyKey = :key")
  Optional<InventoryReceipt> findByIdempotencyKeyForUpdate(@Param("key") String key);
}
