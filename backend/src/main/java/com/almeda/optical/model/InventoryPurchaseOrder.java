package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_purchase_orders")
public class InventoryPurchaseOrder {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(length = 100)
  private String reference;

  @Column(length = 255)
  private String supplier;

  @Column(name = "expected_date")
  private LocalDate expectedDate;

  @Column(nullable = false, length = 30)
  private String status;

  @Column(name = "created_by")
  private Integer createdBy;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public InventoryPurchaseOrder() {}

  public Integer getId() { return id; }
  public String getReference() { return reference; }
  public void setReference(String reference) { this.reference = reference; }
  public String getSupplier() { return supplier; }
  public void setSupplier(String supplier) { this.supplier = supplier; }
  public LocalDate getExpectedDate() { return expectedDate; }
  public void setExpectedDate(LocalDate expectedDate) { this.expectedDate = expectedDate; }
  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }
  public Integer getCreatedBy() { return createdBy; }
  public void setCreatedBy(Integer createdBy) { this.createdBy = createdBy; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
