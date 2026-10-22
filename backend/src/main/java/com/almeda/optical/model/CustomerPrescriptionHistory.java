package com.almeda.optical.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "customer_prescription_history")
public class CustomerPrescriptionHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "customer_id", nullable = false)
  private Integer customerId;

  @Column(name = "previous_od", length = 100)
  private String previousOd;

  @Column(name = "previous_os", length = 100)
  private String previousOs;

  @Column(name = "previous_pd", length = 100)
  private String previousPd;

  @Column(name = "previous_rx_by", length = 255)
  private String previousRxBy;

  @Column(name = "updated_od", length = 100)
  private String updatedOd;

  @Column(name = "updated_os", length = 100)
  private String updatedOs;

  @Column(name = "updated_pd", length = 100)
  private String updatedPd;

  @Column(name = "updated_rx_by", length = 255)
  private String updatedRxBy;

  @Column(name = "updated_by_user_id", nullable = false)
  private Integer updatedByUserId;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  public CustomerPrescriptionHistory() {}

  public CustomerPrescriptionHistory(Integer customerId, String previousOd, String previousOs,
                                     String previousPd, String previousRxBy, String updatedOd,
                                     String updatedOs, String updatedPd, String updatedRxBy,
                                     Integer updatedByUserId,
                                     LocalDateTime updatedAt) {
    this.customerId = customerId;
    this.previousOd = previousOd;
    this.previousOs = previousOs;
    this.previousPd = previousPd;
    this.previousRxBy = previousRxBy;
    this.updatedOd = updatedOd;
    this.updatedOs = updatedOs;
    this.updatedPd = updatedPd;
    this.updatedRxBy = updatedRxBy;
    this.updatedByUserId = updatedByUserId;
    this.updatedAt = updatedAt;
  }

  public Integer getId() { return id; }
  public Integer getCustomerId() { return customerId; }
  public String getPreviousOd() { return previousOd; }
  public String getPreviousOs() { return previousOs; }
  public String getPreviousPd() { return previousPd; }
  public String getPreviousRxBy() { return previousRxBy; }
  public String getUpdatedOd() { return updatedOd; }
  public String getUpdatedOs() { return updatedOs; }
  public String getUpdatedPd() { return updatedPd; }
  public String getUpdatedRxBy() { return updatedRxBy; }
  public Integer getUpdatedByUserId() { return updatedByUserId; }
  public LocalDateTime getUpdatedAt() { return updatedAt; }
}
