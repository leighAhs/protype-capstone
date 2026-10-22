package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryDamagedItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryDamagedItemRepository extends JpaRepository<InventoryDamagedItem, Integer> {
  List<InventoryDamagedItem> findAllByOrderByCreatedAtDescIdDesc();

  @Query("select coalesce(sum(item.remainingQuantity), 0) from InventoryDamagedItem item "
      + "where item.inventoryProductId = :productId")
  Long sumRemainingByProductId(@Param("productId") Integer productId);

  @Query("select coalesce(sum(item.remainingQuantity), 0) from InventoryDamagedItem item "
      + "where item.inventoryProductId = :productId and item.stockCounted = true")
  Long sumStockCountedRemainingByProductId(@Param("productId") Integer productId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select item from InventoryDamagedItem item where item.id = :id")
  Optional<InventoryDamagedItem> findByIdForUpdate(@Param("id") Integer id);
}
