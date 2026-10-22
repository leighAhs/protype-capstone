package com.almeda.optical.repository;

import com.almeda.optical.model.TransactionSmsNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TransactionSmsNotificationRepository extends JpaRepository<TransactionSmsNotification, Integer> {
  Optional<TransactionSmsNotification> findByTxnIdAndMessageType(String txnId, String messageType);
}
