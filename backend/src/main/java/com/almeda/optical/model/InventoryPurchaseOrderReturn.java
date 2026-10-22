package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_purchase_order_returns")
public class InventoryPurchaseOrderReturn {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "purchase_order_line_id", nullable = false)
  private Integer purchaseOrderLineId;

  @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
  private String idempotencyKey;

  @Column(nullable = false)
  private Integer quantity;

  @Column(name = "user_id")
  private Integer userId;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public InventoryPurchaseOrderReturn() {}

  public Integer getId() { return id; }
  public Integer getPurchaseOrderLineId() { return purchaseOrderLineId; }
  public void setPurchaseOrderLineId(Integer purchaseOrderLineId) { this.purchaseOrderLineId = purchaseOrderLineId; }
  public String getIdempotencyKey() { return idempotencyKey; }
  public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
  public Integer getQuantity() { return quantity; }
  public void setQuantity(Integer quantity) { this.quantity = quantity; }
  public Integer getUserId() { return userId; }
  public void setUserId(Integer userId) { this.userId = userId; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
