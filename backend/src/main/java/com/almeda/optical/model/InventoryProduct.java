package com.almeda.optical.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_products")
public class InventoryProduct {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(nullable = false)
  private String name;

  @Column(nullable = false, unique = true)
  private String sku;

  @Column(nullable = false)
  private String category;

  @Column(name = "in_stock", nullable = false)
  private Integer inStock;

  @Column(name = "reorder_point", nullable = false, updatable = false)
  private Integer legacyReorderPoint = 0;

  @Column(name = "stock_level_pct", nullable = false, updatable = false)
  private Integer legacyStockLevelPct = 0;

  @Column(name = "stock_color", updatable = false)
  private String legacyStockColor;

  @Column(name = "last_updated")
  private String lastUpdated;

  @Column(name = "status", nullable = false, updatable = false)
  private String legacyStatus = "Tracked";

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public InventoryProduct() {}

  public InventoryProduct(Integer id, String name, String sku, String category, Integer inStock,
                         Integer reorderPoint, Integer stockLevelPct, String stockColor,
                         String lastUpdated, String status, LocalDateTime createdAt) {
    this.id = id;
    this.name = name;
    this.sku = sku;
    this.category = category;
    this.inStock = inStock;
    this.legacyReorderPoint = reorderPoint;
    this.legacyStockLevelPct = stockLevelPct;
    this.legacyStockColor = stockColor;
    this.lastUpdated = lastUpdated;
    this.legacyStatus = status;
    this.createdAt = createdAt;
  }

  public Integer getId() {
    return id;
  }

  public void setId(Integer id) {
    this.id = id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getSku() {
    return sku;
  }

  public void setSku(String sku) {
    this.sku = sku;
  }

  public String getCategory() {
    return category;
  }

  public void setCategory(String category) {
    this.category = category;
  }

  public Integer getInStock() {
    return inStock;
  }

  public void setInStock(Integer inStock) {
    this.inStock = inStock;
  }

  @JsonIgnore
  public void setReorderPoint(Integer reorderPoint) {
    this.legacyReorderPoint = reorderPoint;
  }

  public String getLastUpdated() {
    return lastUpdated;
  }

  public void setLastUpdated(String lastUpdated) {
    this.lastUpdated = lastUpdated;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
