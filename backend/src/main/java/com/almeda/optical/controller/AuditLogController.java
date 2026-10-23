package com.almeda.optical.controller;

import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.model.InventoryPurchaseOrder;
import com.almeda.optical.model.InventoryPurchaseOrderLine;
import com.almeda.optical.model.InventoryStaffRequest;
import com.almeda.optical.repository.InventoryPurchaseOrderLineRepository;
import com.almeda.optical.repository.InventoryPurchaseOrderRepository;
import com.almeda.optical.repository.InventoryStaffRequestRepository;
import com.almeda.optical.service.AuthContext;
import com.almeda.optical.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {
  private final UserService userService;
  private final AuthContext authContext;
  private final InventoryStaffRequestRepository staffRequestRepository;
  private final InventoryPurchaseOrderRepository purchaseOrderRepository;
  private final InventoryPurchaseOrderLineRepository purchaseOrderLineRepository;

  public AuditLogController(UserService userService, AuthContext authContext,
                            InventoryStaffRequestRepository staffRequestRepository,
                            InventoryPurchaseOrderRepository purchaseOrderRepository,
                            InventoryPurchaseOrderLineRepository purchaseOrderLineRepository) {
    this.userService = userService;
    this.authContext = authContext;
    this.staffRequestRepository = staffRequestRepository;
    this.purchaseOrderRepository = purchaseOrderRepository;
    this.purchaseOrderLineRepository = purchaseOrderLineRepository;
  }

  @GetMapping
  public ResponseEntity<?> getAuditLogs(HttpSession session) {
    authContext.requireSuperAdmin(session);
    Map<Integer, User> usersById = userService.getUsers().stream()
        .collect(Collectors.toMap(User::getId, user -> user));
    List<AuditEntry> entries = new ArrayList<>(userService.getAllActivityHistory().stream()
        .map(log -> new AuditEntry(log.getId(), log.getUserId(), log.getActivityDescription(),
            log.getActivityType(), log.getEventTimestamp()))
        .toList());
    Set<String> loggedDescriptions = entries.stream().map(AuditEntry::description).collect(Collectors.toSet());
    addUnloggedStaffRequests(entries, loggedDescriptions);
    addUnloggedPurchaseOrders(entries, loggedDescriptions);
    List<Map<String, Object>> logs = entries.stream()
        .sorted(Comparator.comparing(AuditEntry::timestamp).reversed())
        .map(entry -> toResponse(entry, usersById.get(entry.userId()))).toList();
    return ResponseEntity.ok(logs);
  }

  private void addUnloggedStaffRequests(List<AuditEntry> entries, Set<String> loggedDescriptions) {
    for (InventoryStaffRequest request : staffRequestRepository.findAllByOrderByCreatedAtDesc()) {
      String requestReference = "(request #" + request.getId() + ")";
      if (loggedDescriptions.stream().anyMatch(description -> description.contains(requestReference))) continue;
      String quantity = request.getQuantity() == null ? "" : ", quantity " + request.getQuantity();
      String description = "Submitted " + request.getRequestType().toLowerCase().replace('_', ' ')
          + " request for " + request.getProductName() + quantity + " " + requestReference + ".";
      entries.add(new AuditEntry("staff-request-" + request.getId(), request.getStaffUserId(),
          description, "INVENTORY", request.getCreatedAt()));
    }
  }

  private void addUnloggedPurchaseOrders(List<AuditEntry> entries, Set<String> loggedDescriptions) {
    List<InventoryPurchaseOrderLine> lines = purchaseOrderLineRepository.findAll();
    Map<Integer, List<InventoryPurchaseOrderLine>> linesByOrder = lines.stream()
        .collect(Collectors.groupingBy(InventoryPurchaseOrderLine::getPurchaseOrderId));
    for (InventoryPurchaseOrder order : purchaseOrderRepository.findAllByOrderByCreatedAtDescIdDesc()) {
      String reference = "Created purchase order #" + order.getId();
      if (loggedDescriptions.stream().anyMatch(description -> description.contains(reference))) continue;
      String orderedItems = linesByOrder.getOrDefault(order.getId(), List.of()).stream()
          .map(line -> line.getProductNameSnapshot() + " x " + line.getOrderedQuantity())
          .collect(Collectors.joining(", "));
      String description = reference
          + (order.getSupplier() == null ? "" : " for " + order.getSupplier())
          + (orderedItems.isEmpty() ? "." : ": " + orderedItems + ".");
      entries.add(new AuditEntry("purchase-order-" + order.getId(), order.getCreatedBy(),
          description, "INVENTORY", order.getCreatedAt()));
    }
  }

  private Map<String, Object> toResponse(AuditEntry entry, User actor) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("id", entry.id());
    response.put("userId", entry.userId());
    response.put("username", actor == null ? "Unknown user" : actor.getUsername());
    response.put("displayName", actor == null ? "Unknown or deleted user" : actor.getFullName());
    response.put("role", actor == null ? "UNKNOWN" : actor.getRole().name());
    response.put("description", entry.description());
    response.put("type", entry.type());
    response.put("timestamp", entry.timestamp().toString());
    return response;
  }

  private record AuditEntry(Object id, Integer userId, String description, String type,
                            LocalDateTime timestamp) {}
}
