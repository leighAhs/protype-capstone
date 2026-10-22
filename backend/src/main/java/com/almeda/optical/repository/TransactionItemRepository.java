package com.almeda.optical.repository;

import com.almeda.optical.model.TransactionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionItemRepository extends JpaRepository<TransactionItem, Integer> {
  List<TransactionItem> findByTxnIdOrderById(String txnId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select item from TransactionItem item where item.id = :id")
  Optional<TransactionItem> findByIdForUpdate(@Param("id") Integer id);
}
