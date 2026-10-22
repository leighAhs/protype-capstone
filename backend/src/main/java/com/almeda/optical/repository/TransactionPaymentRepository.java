package com.almeda.optical.repository;

import com.almeda.optical.model.TransactionPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionPaymentRepository extends JpaRepository<TransactionPayment, Integer> {
  List<TransactionPayment> findByTxnIdOrderByCreatedAtAscIdAsc(String txnId);
  Optional<TransactionPayment> findByRequestId(String requestId);
}
