package com.almeda.optical.repository;

import com.almeda.optical.model.CustomerPrescriptionHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CustomerPrescriptionHistoryRepository extends JpaRepository<CustomerPrescriptionHistory, Integer> {
  List<CustomerPrescriptionHistory> findByCustomerIdOrderByUpdatedAtDescIdDesc(Integer customerId);
}
