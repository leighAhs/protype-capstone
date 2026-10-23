package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "transaction_items")
public class TransactionItem {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "txn_id", nullable = false)
  private String txnId;

  @Column(name = "item_name", nullable = false)
  private String itemName;

  @Column(nullable = false)
  private Integer quantity;

  @Column(name = "unit_price", nullable = false)
  private Double unitPrice;

  @Column(name = "line_total", nullable = false)
  private Double lineTotal;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "inventory_product_id")
  private Integer inventoryProductId;

  @Column(name = "quantity_returned")
  private Integer quantityReturned = 0;

  @Column(name = "refunded_amount")
  private Double refundedAmount = 0.0;

  @Column(name = "prescription_od", length = 100)
  private String prescriptionOd;

  @Column(name = "prescription_os", length = 100)
  private String prescriptionOs;

  @Column(name = "reading_power", length = 100)
  private String readingPower;

  @Column(name = "prescription_od_astigmatism", length = 100)
  private String prescriptionOdAstigmatism;

  @Column(name = "prescription_os_astigmatism", length = 100)
  private String prescriptionOsAstigmatism;

  @Column(name = "pd", length = 100)
  private String pd;

  @Column(name = "item_type", length = 50)
  private String itemType;

  @Column(name = "sku", length = 100)
  private String sku;

  @Column(name = "rx_by")
  private String rxBy;

  public TransactionItem() {}

  public TransactionItem(Integer id, String txnId, String itemName, Integer quantity, Double unitPrice, Double lineTotal, LocalDateTime createdAt) {
    this.id = id;
    this.txnId = txnId;
    this.itemName = itemName;
    this.quantity = quantity;
    this.unitPrice = unitPrice;
    this.lineTotal = lineTotal;
    this.createdAt = createdAt;
  }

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

  public String getItemName() {
    return itemName;
  }

  public void setItemName(String itemName) {
    this.itemName = itemName;
  }

  public Integer getQuantity() {
    return quantity;
  }

  public void setQuantity(Integer quantity) {
    this.quantity = quantity;
  }

  public Double getUnitPrice() {
    return unitPrice;
  }

  public void setUnitPrice(Double unitPrice) {
    this.unitPrice = unitPrice;
  }

  public Double getLineTotal() {
    return lineTotal;
  }

  public void setLineTotal(Double lineTotal) {
    this.lineTotal = lineTotal;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public Integer getInventoryProductId() { return inventoryProductId; }
  public void setInventoryProductId(Integer inventoryProductId) { this.inventoryProductId = inventoryProductId; }
  public Integer getQuantityReturned() { return quantityReturned == null ? 0 : quantityReturned; }
  public void setQuantityReturned(Integer quantityReturned) { this.quantityReturned = quantityReturned; }
  public Double getRefundedAmount() { return refundedAmount == null ? 0.0 : refundedAmount; }
  public void setRefundedAmount(Double refundedAmount) { this.refundedAmount = refundedAmount; }
  public String getPrescriptionOd() { return prescriptionOd; }
  public void setPrescriptionOd(String prescriptionOd) { this.prescriptionOd = prescriptionOd; }
  public String getPrescriptionOs() { return prescriptionOs; }
  public void setPrescriptionOs(String prescriptionOs) { this.prescriptionOs = prescriptionOs; }
  public String getReadingPower() { return readingPower; }
  public void setReadingPower(String readingPower) { this.readingPower = readingPower; }
  public String getPrescriptionOdAstigmatism() { return prescriptionOdAstigmatism; }
  public void setPrescriptionOdAstigmatism(String prescriptionOdAstigmatism) { this.prescriptionOdAstigmatism = prescriptionOdAstigmatism; }
  public String getPrescriptionOsAstigmatism() { return prescriptionOsAstigmatism; }
  public void setPrescriptionOsAstigmatism(String prescriptionOsAstigmatism) { this.prescriptionOsAstigmatism = prescriptionOsAstigmatism; }
  public String getPd() { return pd; }
  public void setPd(String pd) { this.pd = pd; }
  public String getItemType() { return itemType; }
  public void setItemType(String itemType) { this.itemType = itemType; }
  public String getSku() { return sku; }
  public void setSku(String sku) { this.sku = sku; }
  public String getRxBy() { return rxBy; }
  public void setRxBy(String rxBy) { this.rxBy = rxBy; }
}
