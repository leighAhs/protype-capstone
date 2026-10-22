package com.almeda.optical.repository;

import com.almeda.optical.model.TransactionPurchaseRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TransactionPurchaseRequestRepository extends JpaRepository<TransactionPurchaseRequest, String> {}
