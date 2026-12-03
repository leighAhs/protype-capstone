package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "transaction_backjobs")
public class TransactionBackjob {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "txn_id", nullable = false, length = 100)
  private String txnId;

  @Column(name = "customer_name", nullable = false, length = 255)
  private String customerName;

  @Column(name = "item_name", nullable = false, length = 255)
  private String itemName;

  @Column(nullable = false)
  private Integer quantity;

  @Column(nullable = false, columnDefinition = "tinyint(1)")
  private Boolean damaged = false;

  @Column(length = 500)
  private String notes;

  @Column(nullable = false, length = 20)
  private String status = "PENDING";

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "fixed_at")
  private LocalDateTime fixedAt;

  public Integer getId() { return id; }
  public void setId(Integer id) { this.id = id; }
  public String getTxnId() { return txnId; }
  public void setTxnId(String txnId) { this.txnId = txnId; }
  public String getCustomerName() { return customerName; }
  public void setCustomerName(String customerName) { this.customerName = customerName; }
  public String getItemName() { return itemName; }
  public void setItemName(String itemName) { this.itemName = itemName; }
  public Integer getQuantity() { return quantity; }
  public void setQuantity(Integer quantity) { this.quantity = quantity; }
  public Boolean getDamaged() { return damaged; }
  public void setDamaged(Boolean damaged) { this.damaged = damaged; }
  public String getNotes() { return notes; }
  public void setNotes(String notes) { this.notes = notes; }
  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
  public LocalDateTime getFixedAt() { return fixedAt; }
  public void setFixedAt(LocalDateTime fixedAt) { this.fixedAt = fixedAt; }
}
