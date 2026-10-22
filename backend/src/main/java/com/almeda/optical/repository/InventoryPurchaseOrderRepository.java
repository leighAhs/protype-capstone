package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryPurchaseOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryPurchaseOrderRepository extends JpaRepository<InventoryPurchaseOrder, Integer> {
  List<InventoryPurchaseOrder> findAllByOrderByCreatedAtDescIdDesc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select purchaseOrder from InventoryPurchaseOrder purchaseOrder where purchaseOrder.id = :id")
  Optional<InventoryPurchaseOrder> findByIdForUpdate(@Param("id") Integer id);
}
