package com.almeda.optical.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "pending_transactions")
public class PendingTransaction {
  @Id
  private Integer id;

  @Column(name = "txn_id")
  private String txnId;

  @Column(name = "tx_date")
  private String txDate;

  @Column(name = "customer_name")
  private String customerName;

  private String items;

  @Column(name = "item_type")
  private String itemType;

  private Double amount;
  private String payment;

  @Column(name = "rx_by")
  private String rxBy;

  @Column(name = "item_status")
  private String itemStatus;

  @Column(name = "remaining_balance")
  private Double remainingBalance;

  @Column(name = "refunded_amount")
  private Double refundedAmount = 0.0;

  @Column(name = "refund_status", nullable = false, length = 30)
  private String refundStatus = "NOT_REQUIRED";

  @Column(name = "returned_amount")
  private Double returnedAmount = 0.0;

  @Column(name = "customer_id")
  private Integer customerId;

  @Column(name = "customer_note", length = 300)
  private String customerNote;

  @Column(name = "created_by_user_id")
  private Integer createdByUserId;

  @Column(name = "created_by_username", length = 100)
  private String createdByUsername;

  @Column(name = "created_by_display_name", length = 255)
  private String createdByDisplayName;

  private String status;

  @Column(name = "tx_time")
  private String txTime;

  public Integer getId() {
    return id;
  }

  public void setId(Integer id) {
    this.id = id;
  }

  public String getTxnId() {
    return txnId;
  }

  public void setTxnId(String txnId) {
    this.txnId = txnId;
  }

  public String getTxDate() {
    return txDate;
  }

  public String getCustomerName() {
    return customerName;
  }

  public String getItems() {
    return items;
  }

  public String getItemType() {
    return itemType;
  }

  public Double getAmount() {
    return amount;
  }

  public void setAmount(Double amount) {
    this.amount = amount;
  }

  public String getPayment() {
    return payment;
  }

  public String getRxBy() {
    return rxBy;
  }

  public String getItemStatus() {
    return itemStatus;
  }

  public Double getRemainingBalance() {
    return remainingBalance;
  }

  public void setRemainingBalance(Double remainingBalance) {
    this.remainingBalance = remainingBalance;
  }

  public Double getRefundedAmount() {
    return refundedAmount == null ? 0.0 : refundedAmount;
  }

  public void setRefundedAmount(Double refundedAmount) {
    this.refundedAmount = refundedAmount;
  }

  public String getRefundStatus() {
    return refundStatus;
  }

  public void setRefundStatus(String refundStatus) {
    this.refundStatus = refundStatus;
  }

  public Double getReturnedAmount() {
    return returnedAmount == null ? 0.0 : returnedAmount;
  }

  public void setReturnedAmount(Double returnedAmount) {
    this.returnedAmount = returnedAmount;
  }

  public Integer getCustomerId() {
    return customerId;
  }

  public void setCustomerId(Integer customerId) {
    this.customerId = customerId;
  }

  public String getCustomerNote() {
    return customerNote;
  }

  public void setCustomerNote(String customerNote) {
    this.customerNote = customerNote;
  }

  public Integer getCreatedByUserId() {
    return createdByUserId;
  }

  public void setCreatedByUserId(Integer createdByUserId) {
    this.createdByUserId = createdByUserId;
  }

  public String getCreatedByUsername() {
    return createdByUsername;
  }

  public void setCreatedByUsername(String createdByUsername) {
    this.createdByUsername = createdByUsername;
  }

  public String getCreatedByDisplayName() {
    return createdByDisplayName;
  }

  public void setCreatedByDisplayName(String createdByDisplayName) {
    this.createdByDisplayName = createdByDisplayName;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getTxTime() {
    return txTime;
  }

  public void setItemStatus(String itemStatus) {
    this.itemStatus = itemStatus;
  }
}
