package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_staff_requests")
public class InventoryStaffRequest {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "staff_user_id", nullable = false)
  private Integer staffUserId;

  @Column(name = "staff_name", nullable = false)
  private String staffName;

  @Column(name = "request_type", nullable = false, length = 30)
  private String requestType;

  @Column(name = "product_id", nullable = false)
  private Integer productId;

  @Column(name = "product_name", nullable = false)
  private String productName;

  private Integer quantity;

  @Column(nullable = false, length = 500)
  private String note;

  @Column(nullable = false, length = 20)
  private String status = "NEW";

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public InventoryStaffRequest() {}

  public InventoryStaffRequest(Integer staffUserId, String staffName, String requestType,
                               Integer productId, String productName, Integer quantity, String note) {
    this.staffUserId = staffUserId;
    this.staffName = staffName;
    this.requestType = requestType;
    this.productId = productId;
    this.productName = productName;
    this.quantity = quantity;
    this.note = note;
  }

  @PrePersist
  void setCreatedAt() {
    if (createdAt == null) createdAt = LocalDateTime.now();
  }

  public Integer getId() { return id; }
  public Integer getStaffUserId() { return staffUserId; }
  public String getStaffName() { return staffName; }
  public String getRequestType() { return requestType; }
  public Integer getProductId() { return productId; }
  public String getProductName() { return productName; }
  public Integer getQuantity() { return quantity; }
  public String getNote() { return note; }
  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }
  public LocalDateTime getCreatedAt() { return createdAt; }
}
