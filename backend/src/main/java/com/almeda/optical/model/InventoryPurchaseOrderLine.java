package com.almeda.optical.model;

import jakarta.persistence.*;

@Entity
@Table(name = "inventory_purchase_order_lines")
public class InventoryPurchaseOrderLine {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "purchase_order_id", nullable = false)
  private Integer purchaseOrderId;

  @Column(name = "inventory_product_id", nullable = false)
  private Integer inventoryProductId;

  @Column(name = "sku_snapshot", nullable = false, length = 100)
  private String skuSnapshot;

  @Column(name = "product_name_snapshot", nullable = false)
  private String productNameSnapshot;

  @Column(name = "ordered_quantity", nullable = false)
  private Integer orderedQuantity;

  @Column(name = "received_quantity", nullable = false)
  private Integer receivedQuantity;

  @Column(name = "returned_quantity", nullable = false)
  private Integer returnedQuantity;

  @Column(name = "return_cancelled_quantity", nullable = false)
  private Integer returnCancelledQuantity = 0;

  public InventoryPurchaseOrderLine() {}

  public Integer getId() { return id; }
  public Integer getPurchaseOrderId() { return purchaseOrderId; }
  public void setPurchaseOrderId(Integer purchaseOrderId) { this.purchaseOrderId = purchaseOrderId; }
  public Integer getInventoryProductId() { return inventoryProductId; }
  public void setInventoryProductId(Integer inventoryProductId) { this.inventoryProductId = inventoryProductId; }
  public String getSkuSnapshot() { return skuSnapshot; }
  public void setSkuSnapshot(String skuSnapshot) { this.skuSnapshot = skuSnapshot; }
  public String getProductNameSnapshot() { return productNameSnapshot; }
  public void setProductNameSnapshot(String productNameSnapshot) { this.productNameSnapshot = productNameSnapshot; }
  public Integer getOrderedQuantity() { return orderedQuantity; }
  public void setOrderedQuantity(Integer orderedQuantity) { this.orderedQuantity = orderedQuantity; }
  public Integer getReceivedQuantity() { return receivedQuantity; }
  public void setReceivedQuantity(Integer receivedQuantity) { this.receivedQuantity = receivedQuantity; }
  public Integer getReturnedQuantity() { return returnedQuantity; }
  public void setReturnedQuantity(Integer returnedQuantity) { this.returnedQuantity = returnedQuantity; }
  public Integer getReturnCancelledQuantity() { return returnCancelledQuantity == null ? 0 : returnCancelledQuantity; }
  public void setReturnCancelledQuantity(Integer returnCancelledQuantity) { this.returnCancelledQuantity = returnCancelledQuantity; }
}
