package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Integer> {
  List<InventoryMovement> findByInventoryProductIdOrderByCreatedAtDescIdDesc(Integer inventoryProductId);
}
