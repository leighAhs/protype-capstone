package com.almeda.optical.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

@Entity
@Table(name = "transaction_sms_notifications",
    uniqueConstraints = @UniqueConstraint(name = "uk_transaction_sms_txn_type",
        columnNames = {"txn_id", "message_type"}))
public class TransactionSmsNotification {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "txn_id", nullable = false, length = 50)
  private String txnId;

  @Column(name = "message_type", nullable = false, length = 30)
  private String messageType;

  @Column(nullable = false, length = 20)
  private String status;

  @Column(name = "provider_message_id", length = 100)
  private String providerMessageId;

  @Column(name = "status_message", nullable = false, length = 500)
  private String statusMessage;

  @Column(name = "consented_at", nullable = false)
  private LocalDateTime consentedAt;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  public TransactionSmsNotification() {}

  public TransactionSmsNotification(String txnId, String messageType, String status, String statusMessage,
                                    LocalDateTime consentedAt, LocalDateTime now) {
    this.txnId = txnId;
    this.messageType = messageType;
    this.status = status;
    this.statusMessage = statusMessage;
    this.consentedAt = consentedAt;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public Integer getId() { return id; }
  public String getTxnId() { return txnId; }
  public String getMessageType() { return messageType; }
  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }
  public String getProviderMessageId() { return providerMessageId; }
  public void setProviderMessageId(String providerMessageId) { this.providerMessageId = providerMessageId; }
  public String getStatusMessage() { return statusMessage; }
  public void setStatusMessage(String statusMessage) { this.statusMessage = statusMessage; }
  public LocalDateTime getConsentedAt() { return consentedAt; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public LocalDateTime getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
