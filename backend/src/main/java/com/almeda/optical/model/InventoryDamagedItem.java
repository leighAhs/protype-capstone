package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_damaged_items")
public class InventoryDamagedItem {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "inventory_product_id", nullable = false)
  private Integer inventoryProductId;

  @Column(name = "sku_snapshot", nullable = false, length = 100)
  private String skuSnapshot;

  @Column(name = "product_name_snapshot", nullable = false)
  private String productNameSnapshot;

  @Column(nullable = false)
  private Integer quantity;

  @Column(name = "remaining_quantity", nullable = false)
  private Integer remainingQuantity;

  @Column(name = "return_cancelled_quantity", nullable = false)
  private Integer returnCancelledQuantity = 0;

  @Column(name = "stock_counted", nullable = false)
  private boolean stockCounted;

  @Column(length = 500)
  private String notes;

  @Column(name = "user_id")
  private Integer userId;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public InventoryDamagedItem() {}

  public Integer getId() { return id; }
  public Integer getInventoryProductId() { return inventoryProductId; }
  public void setInventoryProductId(Integer inventoryProductId) { this.inventoryProductId = inventoryProductId; }
  public String getSkuSnapshot() { return skuSnapshot; }
  public void setSkuSnapshot(String skuSnapshot) { this.skuSnapshot = skuSnapshot; }
  public String getProductNameSnapshot() { return productNameSnapshot; }
  public void setProductNameSnapshot(String productNameSnapshot) { this.productNameSnapshot = productNameSnapshot; }
  public Integer getQuantity() { return quantity; }
  public void setQuantity(Integer quantity) { this.quantity = quantity; }
  public Integer getRemainingQuantity() { return remainingQuantity; }
  public void setRemainingQuantity(Integer remainingQuantity) { this.remainingQuantity = remainingQuantity; }
  public Integer getReturnCancelledQuantity() { return returnCancelledQuantity == null ? 0 : returnCancelledQuantity; }
  public void setReturnCancelledQuantity(Integer returnCancelledQuantity) { this.returnCancelledQuantity = returnCancelledQuantity; }
  public boolean isStockCounted() { return stockCounted; }
  public void setStockCounted(boolean stockCounted) { this.stockCounted = stockCounted; }
  public String getNotes() { return notes; }
  public void setNotes(String notes) { this.notes = notes; }
  public Integer getUserId() { return userId; }
  public void setUserId(Integer userId) { this.userId = userId; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
