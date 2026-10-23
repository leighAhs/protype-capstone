package com.almeda.optical.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "transactions")
public class Transaction {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "txn_id", nullable = false, unique = true)
  private String txnId;

  @Column(name = "tx_date", nullable = false)
  private String txDate;

  @Column(name = "customer_name", nullable = false)
  private String customerName;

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

  @Column(name = "sms_consent", nullable = false)
  private Boolean smsConsent = false;

  @Column(name = "is_historical", nullable = false)
  private Boolean historical = false;

  @Column(nullable = false)
  private String items;

  @Column(name = "item_type")
  private String itemType;

  @Column(name = "prescription_od")
  private String prescriptionOd;

  @Column(name = "prescription_os")
  private String prescriptionOs;

  @Column(name = "pd")
  private String pd;

  @Column(name = "reading_power", length = 100)
  private String readingPower;

  @Column(name = "prescription_od_astigmatism", length = 100)
  private String prescriptionOdAstigmatism;

  @Column(name = "prescription_os_astigmatism", length = 100)
  private String prescriptionOsAstigmatism;

  @Column(name = "lens_type", length = 100)
  private String lensType;

  @Column(name = "photochromic_color", length = 50)
  private String photochromicColor;

  @Column(name = "lens_price")
  private Double lensPrice;

  @Column(name = "frame_discount")
  private Double frameDiscount;

  @Column(nullable = false)
  private Double amount;

  @Column(name = "refunded_amount")
  private Double refundedAmount = 0.0;

  @Column(name = "refund_status", nullable = false, length = 30)
  private String refundStatus = "NOT_REQUIRED";

  @Column(name = "returned_amount")
  private Double returnedAmount = 0.0;

  @Column(nullable = false)
  private String payment;

  @Column(name = "rx_by")
  private String rxBy;

  @Column(name = "item_status")
  private String itemStatus;

  @Column(name = "remaining_balance")
  private Double remainingBalance;

  @Column(nullable = false)
  private String status;

  @Column(name = "tx_time", nullable = false)
  private String txTime;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public Transaction() {}

  public Transaction(Integer id, String txnId, String txDate, String customerName, String items,
                    Double amount, String payment, String status, String txTime, LocalDateTime createdAt) {
    this.id = id;
    this.txnId = txnId;
    this.txDate = txDate;
    this.customerName = customerName;
    this.items = items;
    this.amount = amount;
    this.payment = payment;
    this.status = status;
    this.txTime = txTime;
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

  public String getTxDate() {
    return txDate;
  }

  public void setTxDate(String txDate) {
    this.txDate = txDate;
  }

  public String getCustomerName() {
    return customerName;
  }

  public void setCustomerName(String customerName) {
    this.customerName = customerName;
  }

  public Integer getCustomerId() { return customerId; }
  public void setCustomerId(Integer customerId) { this.customerId = customerId; }
  public String getCustomerNote() { return customerNote; }
  public void setCustomerNote(String customerNote) { this.customerNote = customerNote; }
  public Integer getCreatedByUserId() { return createdByUserId; }
  public void setCreatedByUserId(Integer createdByUserId) { this.createdByUserId = createdByUserId; }
  public String getCreatedByUsername() { return createdByUsername; }
  public void setCreatedByUsername(String createdByUsername) { this.createdByUsername = createdByUsername; }
  public String getCreatedByDisplayName() { return createdByDisplayName; }
  public void setCreatedByDisplayName(String createdByDisplayName) { this.createdByDisplayName = createdByDisplayName; }
  public boolean hasSmsConsent() { return Boolean.TRUE.equals(smsConsent); }
  public boolean getSmsConsent() { return hasSmsConsent(); }
  public void setSmsConsent(Boolean smsConsent) { this.smsConsent = Boolean.TRUE.equals(smsConsent); }
  public boolean isHistorical() { return Boolean.TRUE.equals(historical); }
  public void setHistorical(Boolean historical) { this.historical = Boolean.TRUE.equals(historical); }

  public String getItems() {
    return items;
  }

  public void setItems(String items) {
    this.items = items;
  }

  public String getItemType() {
    return itemType;
  }

  public void setItemType(String itemType) {
    this.itemType = itemType;
  }

  public String getPrescriptionOd() { return prescriptionOd; }
  public void setPrescriptionOd(String prescriptionOd) { this.prescriptionOd = prescriptionOd; }
  public String getPrescriptionOs() { return prescriptionOs; }
  public void setPrescriptionOs(String prescriptionOs) { this.prescriptionOs = prescriptionOs; }
  public String getPd() { return pd; }
  public void setPd(String pd) { this.pd = pd; }
  public String getReadingPower() { return readingPower; }
  public void setReadingPower(String readingPower) { this.readingPower = readingPower; }
  public String getPrescriptionOdAstigmatism() { return prescriptionOdAstigmatism; }
  public void setPrescriptionOdAstigmatism(String prescriptionOdAstigmatism) { this.prescriptionOdAstigmatism = prescriptionOdAstigmatism; }
  public String getPrescriptionOsAstigmatism() { return prescriptionOsAstigmatism; }
  public void setPrescriptionOsAstigmatism(String prescriptionOsAstigmatism) { this.prescriptionOsAstigmatism = prescriptionOsAstigmatism; }
  public String getLensType() { return lensType; }
  public void setLensType(String lensType) { this.lensType = lensType; }
  public String getPhotochromicColor() { return photochromicColor; }
  public void setPhotochromicColor(String photochromicColor) { this.photochromicColor = photochromicColor; }
  public Double getLensPrice() { return lensPrice; }
  public void setLensPrice(Double lensPrice) { this.lensPrice = lensPrice; }
  public Double getFrameDiscount() { return frameDiscount; }
  public void setFrameDiscount(Double frameDiscount) { this.frameDiscount = frameDiscount; }

  public Double getAmount() {
    return amount;
  }

  public void setAmount(Double amount) {
    this.amount = amount;
  }

  public Double getRefundedAmount() { return refundedAmount == null ? 0.0 : refundedAmount; }
  public void setRefundedAmount(Double refundedAmount) { this.refundedAmount = refundedAmount; }
  public String getRefundStatus() { return refundStatus; }
  public void setRefundStatus(String refundStatus) { this.refundStatus = refundStatus; }
  public Double getReturnedAmount() { return returnedAmount == null ? 0.0 : returnedAmount; }
  public void setReturnedAmount(Double returnedAmount) { this.returnedAmount = returnedAmount; }

  public String getPayment() {
    return payment;
  }

  public void setPayment(String payment) {
    this.payment = payment;
  }

  public String getRxBy() {
    return rxBy;
  }

  public void setRxBy(String rxBy) {
    this.rxBy = rxBy;
  }

  public String getItemStatus() {
    return itemStatus;
  }

  public void setItemStatus(String itemStatus) {
    this.itemStatus = itemStatus;
  }

  public Double getRemainingBalance() {
    return remainingBalance;
  }

  public void setRemainingBalance(Double remainingBalance) {
    this.remainingBalance = remainingBalance;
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

  public void setTxTime(String txTime) {
    this.txTime = txTime;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
