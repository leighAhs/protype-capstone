package com.almeda.optical.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "transaction_purchase_requests")
public class TransactionPurchaseRequest {
  @Id
  @Column(name = "request_id", length = 40)
  private String requestId;

  @Column(name = "txn_id", nullable = false)
  private String txnId;

  @Column(name = "customer_id", nullable = false)
  private Integer customerId;

  @Column(name = "user_id", nullable = false)
  private Integer userId;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public TransactionPurchaseRequest() {}

  public TransactionPurchaseRequest(String requestId, String txnId, Integer customerId, Integer userId,
                                    LocalDateTime createdAt) {
    this.requestId = requestId;
    this.txnId = txnId;
    this.customerId = customerId;
    this.userId = userId;
    this.createdAt = createdAt;
  }

  public String getRequestId() { return requestId; }
  public String getTxnId() { return txnId; }
  public Integer getCustomerId() { return customerId; }
  public Integer getUserId() { return userId; }
  public LocalDateTime getCreatedAt() { return createdAt; }
}
