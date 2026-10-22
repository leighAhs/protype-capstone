package com.almeda.optical.repository;

import com.almeda.optical.model.InventorySupplierReturn;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InventorySupplierReturnRepository extends JpaRepository<InventorySupplierReturn, Integer> {
  Optional<InventorySupplierReturn> findByIdempotencyKey(String idempotencyKey);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select supplierReturn from InventorySupplierReturn supplierReturn "
      + "where supplierReturn.idempotencyKey = :key")
  Optional<InventorySupplierReturn> findByIdempotencyKeyForUpdate(@Param("key") String key);
}
