package com.almeda.optical.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "transaction_payments")
public class TransactionPayment {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "txn_id", nullable = false, length = 50)
  private String txnId;

  @Column(nullable = false)
  private Double amount;

  @Column(name = "payment_method", nullable = false, length = 50)
  private String paymentMethod;

  @Column(name = "payment_kind", nullable = false, length = 30)
  private String paymentKind;

  @Column(name = "request_id", unique = true, length = 40)
  private String requestId;

  @Column(name = "user_id")
  private Integer userId;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public TransactionPayment() {}

  public TransactionPayment(String txnId, Double amount, String paymentMethod, String paymentKind,
                            String requestId, Integer userId, LocalDateTime createdAt) {
    this.txnId = txnId;
    this.amount = amount;
    this.paymentMethod = paymentMethod;
    this.paymentKind = paymentKind;
    this.requestId = requestId;
    this.userId = userId;
    this.createdAt = createdAt;
  }

  public Integer getId() { return id; }
  public String getTxnId() { return txnId; }
  public Double getAmount() { return amount; }
  public String getPaymentMethod() { return paymentMethod; }
  public String getPaymentKind() { return paymentKind; }
  public String getRequestId() { return requestId; }
  public Integer getUserId() { return userId; }
  public LocalDateTime getCreatedAt() { return createdAt; }
}
