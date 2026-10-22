package com.almeda.optical.service;

import com.almeda.optical.model.Customer;
import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.repository.CustomerRepository;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@Service
public class CustomerProfileService {
  private final CustomerRepository customerRepository;
  private final UserActivityLogRepository activityLogRepository;

  public CustomerProfileService(CustomerRepository customerRepository,
                                UserActivityLogRepository activityLogRepository) {
    this.customerRepository = customerRepository;
    this.activityLogRepository = activityLogRepository;
  }

  @Transactional
  public Customer update(Integer customerId, CustomerUpdate request, User user) {
    request = validate(request);
    CustomerUpdate validated = request;
    Customer customer = customerRepository.findByIdForUpdate(customerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
    customer.setName(validated.name());
    String[] nameParts = validated.name().split("\\s+");
    customer.setInitials(nameParts.length == 1 ? nameParts[0].substring(0, 1).toUpperCase()
        : (nameParts[0].substring(0, 1) + nameParts[nameParts.length - 1].substring(0, 1)).toUpperCase());
    customer.setContactNumber(validated.contactNumber());
    customer.setAge(validated.age());
    customer.setEmail(validated.email());
    customer.setAddress(validated.address());
    Customer saved = customerRepository.save(customer);
    activityLogRepository.save(new UserActivityLog(null, user.getId(),
        "Updated a customer profile.", "CUSTOMER_PROFILE_UPDATE", LocalDateTime.now()));
    return saved;
  }

  public CustomerUpdate validate(CustomerUpdate request) {
    if (request == null) badRequest("Customer details are required.");
    String name = required(request.name(), "Customer name is required.", 255);
    String contactNumber = optional(request.contactNumber(), "Contact number", 255);
    String address = optional(request.address(), "Address", 255);
    String email = optional(request.email(), "Email", 255);
    if (email != null && (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        || email.length() > 255)) {
      badRequest("Enter a valid email address of 255 characters or fewer.");
    }
    if (request.age() != null && (request.age() < 0 || request.age() > 150)) {
      badRequest("Customer age must be between zero and 150.");
    }
    return new CustomerUpdate(name, contactNumber, request.age(), address, email);
  }

  private static String required(String value, String label, int maxLength) {
    String normalized = optional(value, label, maxLength);
    if (normalized == null) badRequest(label + " is required.");
    return normalized;
  }

  private static String optional(String value, String label, int maxLength) {
    if (value == null || value.isBlank()) return null;
    String normalized = value.trim();
    if (normalized.length() > maxLength || normalized.chars().anyMatch(Character::isISOControl)) {
      badRequest(label + " must be " + maxLength + " characters or fewer and contain no control characters.");
    }
    return normalized;
  }

  private static void badRequest(String message) {
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record CustomerUpdate(String name, String contactNumber, Integer age, String address, String email) {}
}
