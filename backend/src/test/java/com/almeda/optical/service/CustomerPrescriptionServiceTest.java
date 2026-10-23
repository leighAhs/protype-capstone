package com.almeda.optical.service;

import com.almeda.optical.model.Customer;
import com.almeda.optical.model.CustomerPrescriptionHistory;
import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.repository.CustomerPrescriptionHistoryRepository;
import com.almeda.optical.repository.CustomerRepository;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CustomerPrescriptionServiceTest {
  private CustomerRepository customerRepository;
  private CustomerPrescriptionHistoryRepository historyRepository;
  private UserActivityLogRepository activityLogRepository;
  private CustomerPrescriptionService prescriptionService;

  @BeforeEach
  void setUp() {
    customerRepository = mock(CustomerRepository.class);
    historyRepository = mock(CustomerPrescriptionHistoryRepository.class);
    activityLogRepository = mock(UserActivityLogRepository.class);
    prescriptionService = new CustomerPrescriptionService(customerRepository, historyRepository,
        activityLogRepository);
  }

  @Test
  void savesCurrentValuesAndAnAttributedSnapshotWithoutLoggingPrescriptionDetails() {
    Customer customer = customer(10, "-1.00", "+0.50");
    when(customerRepository.findByIdForUpdate(10)).thenReturn(Optional.of(customer));
    when(customerRepository.save(customer)).thenReturn(customer);
    User staff = new User(3, "staff", "hash", "Staff", Role.STAFF);

    CustomerPrescriptionService.PrescriptionResult updated = prescriptionService.update(10,
        new CustomerPrescriptionService.PrescriptionUpdate("-1.25", "+0.75", null, null), staff);

    assertEquals(10, updated.customerId());
    assertEquals("-1.25", updated.prescriptionOd());
    assertEquals("+0.75", updated.prescriptionOs());
    assertEquals("-1.25", customer.getPrescriptionOd());
    assertEquals("+0.75", customer.getPrescriptionOs());
    verify(historyRepository).save(argThat(history -> history.getCustomerId() == 10
        && "-1.00".equals(history.getPreviousOd()) && "+0.50".equals(history.getPreviousOs())
        && history.getPreviousPd() == null && history.getPreviousRxBy() == null
        && "-1.25".equals(history.getUpdatedOd()) && "+0.75".equals(history.getUpdatedOs())
        && history.getUpdatedPd() == null && history.getUpdatedRxBy() == null
        && history.getUpdatedByUserId() == 3));
    verify(activityLogRepository).save(argThat(log -> !log.getActivityDescription().contains("-1.25")
        && !log.getActivityDescription().contains("+0.75")));
  }

  @Test
  void doesNotCreateHistoryWhenPrescriptionHasNotChanged() {
    Customer customer = customer(10, "-1.00", "+0.50");
    when(customerRepository.findByIdForUpdate(10)).thenReturn(Optional.of(customer));

    prescriptionService.update(10,
        new CustomerPrescriptionService.PrescriptionUpdate("-1.00", "+0.50", null, null),
        new User(3, "staff", "hash", "Staff", Role.STAFF));

    verifyNoInteractions(historyRepository, activityLogRepository);
    verify(customerRepository, never()).save(any(Customer.class));
  }

  @Test
  void transactionPrescriptionSyncKeepsHistoryWithoutMislabelingItAsAStandaloneUpdate() {
    Customer customer = customer(10, "-1.00", "+0.50");
    when(customerRepository.findByIdForUpdate(10)).thenReturn(Optional.of(customer));
    when(customerRepository.save(customer)).thenReturn(customer);

    prescriptionService.update(10,
        new CustomerPrescriptionService.PrescriptionUpdate("-1.25", "+0.75", null, null),
        new User(3, "cashier", "hash", "Cashier", Role.CASHIER), false);

    verify(historyRepository).save(any(CustomerPrescriptionHistory.class));
    verifyNoInteractions(activityLogRepository);
  }

  @Test
  void preservesPDAndPrescriberChangesInTheHistorySnapshot() {
    Customer customer = customer(10, "-1.00", "+0.50");
    customer.setPd("63");
    customer.setRxBy("Dr Fictional");
    when(customerRepository.findByIdForUpdate(10)).thenReturn(Optional.of(customer));
    when(customerRepository.save(customer)).thenReturn(customer);

    CustomerPrescriptionService.PrescriptionResult result = prescriptionService.update(10,
        new CustomerPrescriptionService.PrescriptionUpdate("-1.25", "+0.75", "64", "Dr Sample"),
        new User(3, "staff", "hash", "Staff", Role.STAFF));

    assertEquals("64", result.pd());
    assertEquals("Dr Sample", result.rxBy());
    verify(historyRepository).save(argThat(history -> "63".equals(history.getPreviousPd())
        && "Dr Fictional".equals(history.getPreviousRxBy())
        && "64".equals(history.getUpdatedPd()) && "Dr Sample".equals(history.getUpdatedRxBy())));
  }

  @Test
  void preservesReadingPowerAndAstigmatismInTheCustomerAndHistorySnapshot() {
    Customer customer = customer(10, "-1.00", "+0.50");
    customer.setReadingPower("+1.00");
    customer.setPrescriptionOdAstigmatism("-0.25 × 180");
    customer.setPrescriptionOsAstigmatism("-0.50 × 175");
    when(customerRepository.findByIdForUpdate(10)).thenReturn(Optional.of(customer));
    when(customerRepository.save(customer)).thenReturn(customer);

    CustomerPrescriptionService.PrescriptionResult result = prescriptionService.update(10,
        new CustomerPrescriptionService.PrescriptionUpdate("-1.25", "+0.75", "+1.25",
            "-0.50 × 180", "-0.75 × 175", "64", "Dr Sample"),
        new User(3, "staff", "hash", "Staff", Role.STAFF));

    assertEquals("+1.25", customer.getReadingPower());
    assertEquals("-0.50 × 180", customer.getPrescriptionOdAstigmatism());
    assertEquals("-0.75 × 175", customer.getPrescriptionOsAstigmatism());
    assertEquals("+1.25", result.readingPower());
    assertEquals("-0.50 × 180", result.prescriptionOdAstigmatism());
    assertEquals("-0.75 × 175", result.prescriptionOsAstigmatism());
    verify(historyRepository).save(argThat(history -> "+1.00".equals(history.getPreviousReadingPower())
        && "-0.25 × 180".equals(history.getPreviousOdAstigmatism())
        && "-0.50 × 175".equals(history.getPreviousOsAstigmatism())
        && "+1.25".equals(history.getUpdatedReadingPower())
        && "-0.50 × 180".equals(history.getUpdatedOdAstigmatism())
        && "-0.75 × 175".equals(history.getUpdatedOsAstigmatism())));
  }

  @Test
  void rejectsInvalidPrescriptionBeforeChangingTheCustomer() {
    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> prescriptionService.update(10,
            new CustomerPrescriptionService.PrescriptionUpdate("x".repeat(101), "", null, null),
            new User(3, "staff", "hash", "Staff", Role.STAFF)));

    assertEquals(400, exception.getStatusCode().value());
    verifyNoInteractions(customerRepository, historyRepository, activityLogRepository);
  }

  private static Customer customer(Integer id, String od, String os) {
    Customer customer = new Customer();
    customer.setId(id);
    customer.setPrescriptionOd(od);
    customer.setPrescriptionOs(os);
    return customer;
  }
}
