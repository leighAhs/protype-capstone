package com.almeda.optical.service;

import com.almeda.optical.model.Customer;
import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.CustomerRepository;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerProfileServiceTest {
  private CustomerRepository customerRepository;
  private UserActivityLogRepository activityLogRepository;
  private CustomerProfileService service;

  @BeforeEach
  void setUp() {
    customerRepository = mock(CustomerRepository.class);
    activityLogRepository = mock(UserActivityLogRepository.class);
    service = new CustomerProfileService(customerRepository, activityLogRepository);
  }

  @Test
  void updatesCustomerDetailsWithoutReplacingPrescriptionOrPurchaseTotals() {
    Customer customer = new Customer();
    customer.setId(7);
    customer.setPrescriptionOd("-1.00");
    customer.setPd("63");
    customer.setTotalSpend(125.0);
    when(customerRepository.findByIdForUpdate(7)).thenReturn(Optional.of(customer));
    when(customerRepository.save(customer)).thenReturn(customer);
    User staff = new User(4, "staff", "hash", "Staff", Role.STAFF);

    Customer updated = service.update(7, new CustomerProfileService.CustomerUpdate(
        "Fictional Customer", "555-0100", 29, "Example address", "customer@example.test"), staff);

    assertEquals("Fictional Customer", updated.getName());
    assertEquals("FC", updated.getInitials());
    assertEquals("555-0100", updated.getContactNumber());
    assertEquals(29, updated.getAge());
    assertEquals("customer@example.test", updated.getEmail());
    assertEquals("Example address", updated.getAddress());
    assertEquals("-1.00", updated.getPrescriptionOd());
    assertEquals("63", updated.getPd());
    assertEquals(125.0, updated.getTotalSpend());
    verify(activityLogRepository).save(argThat(log ->
        log.getActivityDescription().equals("Updated a customer profile.")
            && log.getUserId() == 4));
  }

  @Test
  void rejectsInvalidAgeAndEmailWithoutChangingCustomer() {
    User staff = new User(4, "staff", "hash", "Staff", Role.STAFF);

    ResponseStatusException ageError = assertThrows(ResponseStatusException.class, () ->
        service.update(7, new CustomerProfileService.CustomerUpdate(
            "Fictional Customer", null, 151, null, null), staff));
    ResponseStatusException emailError = assertThrows(ResponseStatusException.class, () ->
        service.update(7, new CustomerProfileService.CustomerUpdate(
            "Fictional Customer", null, 29, null, "not-an-email"), staff));

    assertEquals(400, ageError.getStatusCode().value());
    assertEquals(400, emailError.getStatusCode().value());
    verifyNoInteractions(customerRepository, activityLogRepository);
  }
}
