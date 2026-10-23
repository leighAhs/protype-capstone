package com.almeda.optical.repository;

import com.almeda.optical.model.InventoryStaffRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryStaffRequestRepository extends JpaRepository<InventoryStaffRequest, Integer> {
  List<InventoryStaffRequest> findAllByOrderByCreatedAtDesc();

  List<InventoryStaffRequest> findAllByStatusOrderByCreatedAtDesc(String status);
}
