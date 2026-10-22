package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovement {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "inventory_product_id", nullable = false)
  private Integer inventoryProductId;

  @Column(name = "transaction_item_id")
  private Integer transactionItemId;

  @Column(name = "user_id")
  private Integer userId;

  @Column(name = "movement_type", nullable = false, length = 30)
  private String movementType;

  @Column(nullable = false)
  private Integer quantity;

  @Column(name = "quantity_before")
  private Integer quantityBefore;

  @Column(name = "quantity_after")
  private Integer quantityAfter;

  @Column(name = "damaged_quantity_before")
  private Integer damagedQuantityBefore;

  @Column(name = "damaged_quantity_after")
  private Integer damagedQuantityAfter;

  @Column(name = "sku_snapshot", length = 100)
  private String skuSnapshot;

  @Column(name = "product_name_snapshot")
  private String productNameSnapshot;

  @Column(length = 500)
  private String notes;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public InventoryMovement() {}

  public InventoryMovement(Integer inventoryProductId, Integer transactionItemId, Integer userId,
                           String movementType, Integer quantity, Integer quantityBefore,
                           Integer quantityAfter, String notes, LocalDateTime createdAt) {
    this.inventoryProductId = inventoryProductId;
    this.transactionItemId = transactionItemId;
    this.userId = userId;
    this.movementType = movementType;
    this.quantity = quantity;
    this.quantityBefore = quantityBefore;
    this.quantityAfter = quantityAfter;
    this.notes = notes;
    this.createdAt = createdAt;
  }

  public InventoryMovement(Integer inventoryProductId, Integer transactionItemId, Integer userId,
                           String movementType, Integer quantity, Integer quantityBefore,
                           Integer quantityAfter, Integer damagedQuantityBefore,
                           Integer damagedQuantityAfter, String skuSnapshot,
                           String productNameSnapshot, String notes, LocalDateTime createdAt) {
    this(inventoryProductId, transactionItemId, userId, movementType, quantity, quantityBefore,
        quantityAfter, notes, createdAt);
    this.damagedQuantityBefore = damagedQuantityBefore;
    this.damagedQuantityAfter = damagedQuantityAfter;
    this.skuSnapshot = skuSnapshot;
    this.productNameSnapshot = productNameSnapshot;
  }

  public Integer getId() { return id; }
  public Integer getInventoryProductId() { return inventoryProductId; }
  public Integer getTransactionItemId() { return transactionItemId; }
  public Integer getUserId() { return userId; }
  public String getMovementType() { return movementType; }
  public Integer getQuantity() { return quantity; }
  public Integer getQuantityBefore() { return quantityBefore; }
  public Integer getQuantityAfter() { return quantityAfter; }
  public Integer getDamagedQuantityBefore() { return damagedQuantityBefore; }
  public Integer getDamagedQuantityAfter() { return damagedQuantityAfter; }
  public String getSkuSnapshot() { return skuSnapshot; }
  public String getProductNameSnapshot() { return productNameSnapshot; }
  public String getNotes() { return notes; }
  public LocalDateTime getCreatedAt() { return createdAt; }
}
