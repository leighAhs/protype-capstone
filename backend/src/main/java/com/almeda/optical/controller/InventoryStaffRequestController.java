package com.almeda.optical.controller;

import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.InventoryStaffRequest;
import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.InventoryStaffRequestRepository;
import com.almeda.optical.service.UserService;
import com.almeda.optical.service.AuthContext;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/inventory/requests")
public class InventoryStaffRequestController {
  private static final Set<String> REQUEST_TYPES = Set.of("LOW_STOCK", "RESTOCK", "DAMAGED");

  private final AuthContext authContext;
  private final InventoryProductRepository productRepository;
  private final InventoryStaffRequestRepository requestRepository;
  private final UserService userService;

  public InventoryStaffRequestController(AuthContext authContext,
                                         InventoryProductRepository productRepository,
                                         InventoryStaffRequestRepository requestRepository,
                                         UserService userService) {
    this.authContext = authContext;
    this.productRepository = productRepository;
    this.requestRepository = requestRepository;
    this.userService = userService;
  }

  @PostMapping
  @Transactional
  public ResponseEntity<?> createRequest(HttpSession session, @RequestBody StaffRequestPayload payload) {
    User staff = authContext.requireUser(session);
    if (staff.getRole() != Role.STAFF) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only staff can submit inventory requests.");
    }
    if (payload == null || payload.requestType() == null || !REQUEST_TYPES.contains(payload.requestType())
        || payload.productId() == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a request type and inventory product.");
    }
    if (payload.quantity() != null && payload.quantity() < 1) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be greater than zero.");
    }
    String note = payload.note() == null ? "" : payload.note().trim();
    if (note.length() > 500) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notes must be 500 characters or fewer.");
    }
    InventoryProduct product = productRepository.findById(payload.productId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory product not found."));
    InventoryStaffRequest saved = requestRepository.save(new InventoryStaffRequest(
        staff.getId(), staff.getFullName(), payload.requestType(), product.getId(), product.getName(),
        payload.quantity(), note));
    userService.logActivity(staff.getId(), "Submitted " + payload.requestType().toLowerCase().replace('_', ' ')
        + " request for " + product.getName()
        + (payload.quantity() == null ? "" : ", quantity " + payload.quantity())
        + " (request #" + saved.getId() + ").");
    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(saved));
  }

  @GetMapping
  public List<Map<String, Object>> getRequests(HttpSession session) {
    authContext.requireAdmin(session);
    return requestRepository.findAllByStatusOrderByCreatedAtDesc("NEW").stream().map(this::toResponse).toList();
  }

  @PutMapping("/{requestId}")
  @Transactional
  public Map<String, Object> resolveRequest(HttpSession session, @PathVariable Integer requestId) {
    User admin = authContext.requireAdmin(session);
    InventoryStaffRequest request = requestRepository.findById(requestId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory request not found."));
    request.setStatus("RESOLVED");
    InventoryStaffRequest resolved = requestRepository.save(request);
    userService.logActivity(admin.getId(), "Resolved inventory request #" + requestId
        + " submitted by " + request.getStaffName() + " for " + request.getProductName() + ".");
    return toResponse(resolved);
  }

  private Map<String, Object> toResponse(InventoryStaffRequest request) {
    return Map.of(
        "id", request.getId(),
        "staffUserId", request.getStaffUserId(),
        "staffName", request.getStaffName(),
        "requestType", request.getRequestType(),
        "productId", request.getProductId(),
        "productName", request.getProductName(),
        "quantity", request.getQuantity() == null ? 0 : request.getQuantity(),
        "note", request.getNote(),
        "status", request.getStatus(),
        "createdAt", request.getCreatedAt().toString());
  }

  private record StaffRequestPayload(String requestType, Integer productId, Integer quantity, String note) {}
}
