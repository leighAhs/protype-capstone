package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryPurchaseOrderLine;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryPurchaseOrderLineRepository extends JpaRepository<InventoryPurchaseOrderLine, Integer> {
  List<InventoryPurchaseOrderLine> findAllByPurchaseOrderIdOrderById(Integer purchaseOrderId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select line from InventoryPurchaseOrderLine line where line.id = :id")
  Optional<InventoryPurchaseOrderLine> findByIdForUpdate(@Param("id") Integer id);
}
