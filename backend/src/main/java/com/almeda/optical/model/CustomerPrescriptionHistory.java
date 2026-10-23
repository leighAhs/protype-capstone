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

  @Column(name = "previous_reading_power", length = 100)
  private String previousReadingPower;

  @Column(name = "previous_od_astigmatism", length = 100)
  private String previousOdAstigmatism;

  @Column(name = "previous_os_astigmatism", length = 100)
  private String previousOsAstigmatism;

  @Column(name = "previous_pd", length = 100)
  private String previousPd;

  @Column(name = "previous_rx_by", length = 255)
  private String previousRxBy;

  @Column(name = "updated_od", length = 100)
  private String updatedOd;

  @Column(name = "updated_os", length = 100)
  private String updatedOs;

  @Column(name = "updated_reading_power", length = 100)
  private String updatedReadingPower;

  @Column(name = "updated_od_astigmatism", length = 100)
  private String updatedOdAstigmatism;

  @Column(name = "updated_os_astigmatism", length = 100)
  private String updatedOsAstigmatism;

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
    this(customerId, previousOd, previousOs, null, null, null, previousPd, previousRxBy,
        updatedOd, updatedOs, null, null, null, updatedPd, updatedRxBy, updatedByUserId, updatedAt);
  }

  public CustomerPrescriptionHistory(Integer customerId, String previousOd, String previousOs,
                                     String previousReadingPower, String previousOdAstigmatism,
                                     String previousOsAstigmatism, String previousPd, String previousRxBy,
                                     String updatedOd, String updatedOs, String updatedReadingPower,
                                     String updatedOdAstigmatism, String updatedOsAstigmatism,
                                     String updatedPd, String updatedRxBy, Integer updatedByUserId,
                                     LocalDateTime updatedAt) {
    this.customerId = customerId;
    this.previousOd = previousOd;
    this.previousOs = previousOs;
    this.previousReadingPower = previousReadingPower;
    this.previousOdAstigmatism = previousOdAstigmatism;
    this.previousOsAstigmatism = previousOsAstigmatism;
    this.previousPd = previousPd;
    this.previousRxBy = previousRxBy;
    this.updatedOd = updatedOd;
    this.updatedOs = updatedOs;
    this.updatedReadingPower = updatedReadingPower;
    this.updatedOdAstigmatism = updatedOdAstigmatism;
    this.updatedOsAstigmatism = updatedOsAstigmatism;
    this.updatedPd = updatedPd;
    this.updatedRxBy = updatedRxBy;
    this.updatedByUserId = updatedByUserId;
    this.updatedAt = updatedAt;
  }

  public Integer getId() { return id; }
  public Integer getCustomerId() { return customerId; }
  public String getPreviousOd() { return previousOd; }
  public String getPreviousOs() { return previousOs; }
  public String getPreviousReadingPower() { return previousReadingPower; }
  public String getPreviousOdAstigmatism() { return previousOdAstigmatism; }
  public String getPreviousOsAstigmatism() { return previousOsAstigmatism; }
  public String getPreviousPd() { return previousPd; }
  public String getPreviousRxBy() { return previousRxBy; }
  public String getUpdatedOd() { return updatedOd; }
  public String getUpdatedOs() { return updatedOs; }
  public String getUpdatedReadingPower() { return updatedReadingPower; }
  public String getUpdatedOdAstigmatism() { return updatedOdAstigmatism; }
  public String getUpdatedOsAstigmatism() { return updatedOsAstigmatism; }
  public String getUpdatedPd() { return updatedPd; }
  public String getUpdatedRxBy() { return updatedRxBy; }
  public Integer getUpdatedByUserId() { return updatedByUserId; }
  public LocalDateTime getUpdatedAt() { return updatedAt; }
}
