package com.almeda.optical.repository;

import com.almeda.optical.model.PendingTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@Repository
public interface PendingTransactionRepository extends JpaRepository<PendingTransaction, Integer> {
  Optional<PendingTransaction> findByTxnId(String txnId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select pending from PendingTransaction pending where pending.txnId = :txnId")
  Optional<PendingTransaction> findByTxnIdForUpdate(@Param("txnId") String txnId);
}
