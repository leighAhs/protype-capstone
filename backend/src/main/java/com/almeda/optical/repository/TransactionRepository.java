package com.almeda.optical.repository;

import com.almeda.optical.model.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Integer> {
  Optional<Transaction> findByTxnId(String txnId);
  List<Transaction> findByCustomerIdOrderByCreatedAtDesc(Integer customerId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select transaction from Transaction transaction where transaction.txnId = :txnId")
  Optional<Transaction> findByTxnIdForUpdate(@Param("txnId") String txnId);
}
