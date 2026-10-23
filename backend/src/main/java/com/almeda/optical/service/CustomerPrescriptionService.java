package com.almeda.optical.service;

import com.almeda.optical.model.Customer;
import com.almeda.optical.model.CustomerPrescriptionHistory;
import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.repository.CustomerPrescriptionHistoryRepository;
import com.almeda.optical.repository.CustomerRepository;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class CustomerPrescriptionService {
  private final CustomerRepository customerRepository;
  private final CustomerPrescriptionHistoryRepository historyRepository;
  private final UserActivityLogRepository activityLogRepository;

  public CustomerPrescriptionService(CustomerRepository customerRepository,
                                     CustomerPrescriptionHistoryRepository historyRepository,
                                     UserActivityLogRepository activityLogRepository) {
    this.customerRepository = customerRepository;
    this.historyRepository = historyRepository;
    this.activityLogRepository = activityLogRepository;
  }

  @Transactional
  public PrescriptionResult update(Integer customerId, PrescriptionUpdate request, User user) {
    return update(customerId, request, user, true);
  }

  @Transactional
  public PrescriptionResult update(Integer customerId, PrescriptionUpdate request, User user,
                                   boolean recordStandaloneActivity) {
    if (request == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Prescription details are required.");
    }
    String updatedOd = normalize(request.prescriptionOd(), "OD (right)", 100);
    String updatedOs = normalize(request.prescriptionOs(), "OS (left)", 100);
    String updatedReadingPower = normalize(request.readingPower(), "Reading power", 100);
    String updatedOdAstigmatism = normalize(request.prescriptionOdAstigmatism(), "OD astigmatism", 100);
    String updatedOsAstigmatism = normalize(request.prescriptionOsAstigmatism(), "OS astigmatism", 100);
    String updatedPd = normalize(request.pd(), "PD", 100);
    String updatedRxBy = normalize(request.rxBy(), "RX BY", 255);
    Customer customer = customerRepository.findByIdForUpdate(customerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
    String previousOd = customer.getPrescriptionOd();
    String previousOs = customer.getPrescriptionOs();
    String previousReadingPower = customer.getReadingPower();
    String previousOdAstigmatism = customer.getPrescriptionOdAstigmatism();
    String previousOsAstigmatism = customer.getPrescriptionOsAstigmatism();
    String previousPd = customer.getPd();
    String previousRxBy = customer.getRxBy();
    if (equals(previousOd, updatedOd) && equals(previousOs, updatedOs)
        && equals(previousReadingPower, updatedReadingPower)
        && equals(previousOdAstigmatism, updatedOdAstigmatism)
        && equals(previousOsAstigmatism, updatedOsAstigmatism)
        && equals(previousPd, updatedPd) && equals(previousRxBy, updatedRxBy)) {
      return new PrescriptionResult(customerId, previousOd, previousOs, previousReadingPower,
          previousOdAstigmatism, previousOsAstigmatism, previousPd, previousRxBy);
    }

    LocalDateTime now = LocalDateTime.now();
    historyRepository.save(new CustomerPrescriptionHistory(customerId, previousOd, previousOs,
        previousReadingPower, previousOdAstigmatism, previousOsAstigmatism, previousPd, previousRxBy,
        updatedOd, updatedOs, updatedReadingPower, updatedOdAstigmatism, updatedOsAstigmatism,
        updatedPd, updatedRxBy, user.getId(), now));
    customer.setPrescriptionOd(updatedOd);
    customer.setPrescriptionOs(updatedOs);
    customer.setReadingPower(updatedReadingPower);
    customer.setPrescriptionOdAstigmatism(updatedOdAstigmatism);
    customer.setPrescriptionOsAstigmatism(updatedOsAstigmatism);
    customer.setPd(updatedPd);
    customer.setRxBy(updatedRxBy);
    customerRepository.save(customer);
    if (recordStandaloneActivity) {
      activityLogRepository.save(new UserActivityLog(null, user.getId(),
          "Updated a customer prescription.", "PRESCRIPTION_UPDATE", now));
    }
    return new PrescriptionResult(customerId, updatedOd, updatedOs, updatedReadingPower,
        updatedOdAstigmatism, updatedOsAstigmatism, updatedPd, updatedRxBy);
  }

  @Transactional
  public void recordInitial(Customer customer, User user) {
    customer.setPrescriptionOd(normalize(customer.getPrescriptionOd(), "OD (right)", 100));
    customer.setPrescriptionOs(normalize(customer.getPrescriptionOs(), "OS (left)", 100));
    customer.setReadingPower(normalize(customer.getReadingPower(), "Reading power", 100));
    customer.setPrescriptionOdAstigmatism(normalize(customer.getPrescriptionOdAstigmatism(), "OD astigmatism", 100));
    customer.setPrescriptionOsAstigmatism(normalize(customer.getPrescriptionOsAstigmatism(), "OS astigmatism", 100));
    customer.setPd(normalize(customer.getPd(), "PD", 100));
    customer.setRxBy(normalize(customer.getRxBy(), "RX BY", 255));
    if (customer.getPrescriptionOd() == null && customer.getPrescriptionOs() == null
        && customer.getReadingPower() == null && customer.getPrescriptionOdAstigmatism() == null
        && customer.getPrescriptionOsAstigmatism() == null
        && customer.getPd() == null && customer.getRxBy() == null) return;
    LocalDateTime now = LocalDateTime.now();
    historyRepository.save(new CustomerPrescriptionHistory(customer.getId(), null, null, null, null,
        null, null, null, customer.getPrescriptionOd(), customer.getPrescriptionOs(),
        customer.getReadingPower(), customer.getPrescriptionOdAstigmatism(),
        customer.getPrescriptionOsAstigmatism(), customer.getPd(), customer.getRxBy(), user.getId(), now));
    activityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Recorded a customer prescription.", "PRESCRIPTION_UPDATE", now));
  }

  @Transactional(readOnly = true)
  public List<CustomerPrescriptionHistory> history(Integer customerId) {
    if (!customerRepository.existsById(customerId)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found.");
    }
    return historyRepository.findByCustomerIdOrderByUpdatedAtDescIdDesc(customerId);
  }

  private static String normalize(String value, String label, int maxLength) {
    if (value == null || value.isBlank()) return null;
    String normalized = value.trim();
    if (normalized.length() > maxLength || normalized.chars().anyMatch(Character::isISOControl)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          label + " must be " + maxLength + " characters or fewer and contain no control characters.");
    }
    return normalized;
  }

  private static boolean equals(String first, String second) {
    return first == null ? second == null : first.equals(second);
  }

  public record PrescriptionUpdate(String prescriptionOd, String prescriptionOs, String readingPower,
                                   String prescriptionOdAstigmatism, String prescriptionOsAstigmatism,
                                   String pd, String rxBy) {
    public PrescriptionUpdate(String prescriptionOd, String prescriptionOs, String pd, String rxBy) {
      this(prescriptionOd, prescriptionOs, null, null, null, pd, rxBy);
    }
  }
  public record PrescriptionResult(Integer customerId, String prescriptionOd, String prescriptionOs,
                                   String readingPower, String prescriptionOdAstigmatism,
                                   String prescriptionOsAstigmatism, String pd, String rxBy) {}
}
