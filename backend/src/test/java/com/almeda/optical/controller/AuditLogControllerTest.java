package com.almeda.optical.controller;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.InventoryPurchaseOrder;
import com.almeda.optical.model.InventoryPurchaseOrderLine;
import com.almeda.optical.model.InventoryStaffRequest;
import com.almeda.optical.model.User;
import com.almeda.optical.model.UserActivityLog;
import com.almeda.optical.repository.InventoryPurchaseOrderLineRepository;
import com.almeda.optical.repository.InventoryPurchaseOrderRepository;
import com.almeda.optical.repository.InventoryStaffRequestRepository;
import com.almeda.optical.repository.UserRepository;
import com.almeda.optical.service.AuthContext;
import com.almeda.optical.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditLogControllerTest {
  private MockMvc mockMvc;
  private UserService userService;
  private InventoryStaffRequestRepository staffRequests;
  private InventoryPurchaseOrderRepository purchaseOrders;
  private InventoryPurchaseOrderLineRepository purchaseOrderLines;

  @BeforeEach
  void setUp() {
    UserRepository users = mock(UserRepository.class);
    when(users.findById(1)).thenReturn(Optional.of(new User(1, "admin", "hash", "Admin", Role.ADMIN)));
    when(users.findById(2)).thenReturn(Optional.of(new User(2, "owner", "hash", "Owner", Role.SUPER_ADMIN)));
    userService = mock(UserService.class);
    staffRequests = mock(InventoryStaffRequestRepository.class);
    purchaseOrders = mock(InventoryPurchaseOrderRepository.class);
    purchaseOrderLines = mock(InventoryPurchaseOrderLineRepository.class);
    when(staffRequests.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
    when(purchaseOrders.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());
    when(purchaseOrderLines.findAll()).thenReturn(List.of());
    mockMvc = MockMvcBuilders.standaloneSetup(
        new AuditLogController(userService, new AuthContext(users),
            staffRequests, purchaseOrders, purchaseOrderLines)).build();
  }

  @Test
  void allAuditLogsAreOnlyAvailableToSuperAdmins() throws Exception {
    mockMvc.perform(get("/api/audit-logs").sessionAttr("userId", 1))
        .andExpect(status().isForbidden());
    verify(userService, never()).getAllActivityHistory();

    when(userService.getUsers()).thenReturn(List.of(
        new User(1, "admin", "hash", "Admin", Role.ADMIN),
        new User(2, "owner", "hash", "Owner", Role.SUPER_ADMIN)));
    when(userService.getAllActivityHistory()).thenReturn(List.of(
        new UserActivityLog(12, 1, "Created purchase order #44", "INVENTORY",
            LocalDateTime.parse("2026-10-23T09:30:00"))));

    mockMvc.perform(get("/api/audit-logs").sessionAttr("userId", 2))
        .andExpect(status().isOk())
        .andExpect(content().json("""
            [{
              "id":12,
              "userId":1,
              "username":"admin",
              "displayName":"Admin",
              "role":"ADMIN",
              "description":"Created purchase order #44",
              "type":"INVENTORY",
              "timestamp":"2026-10-23T09:30"
            }]
            """));
  }

  @Test
  void priorStaffRequestsAndPurchaseOrdersAreIncludedAlongsideNewAuditEvents() throws Exception {
    when(userService.getUsers()).thenReturn(List.of(
        new User(1, "staff", "hash", "Staff", Role.STAFF),
        new User(2, "admin", "hash", "Admin", Role.ADMIN),
        new User(3, "owner", "hash", "Owner", Role.SUPER_ADMIN)));
    when(userService.getAllActivityHistory()).thenReturn(List.of());

    InventoryStaffRequest request = new InventoryStaffRequest(
        1, "Staff", "RESTOCK", 9, "Classic frame", 2, "Need stock");
    ReflectionTestUtils.setField(request, "id", 18);
    ReflectionTestUtils.setField(request, "createdAt", LocalDateTime.parse("2026-10-23T09:20:00"));
    when(staffRequests.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(request));

    InventoryPurchaseOrder order = new InventoryPurchaseOrder();
    ReflectionTestUtils.setField(order, "id", 24);
    order.setCreatedBy(2);
    order.setSupplier("Frame supplier");
    order.setCreatedAt(LocalDateTime.parse("2026-10-23T09:10:00"));
    InventoryPurchaseOrderLine line = new InventoryPurchaseOrderLine();
    line.setPurchaseOrderId(24);
    line.setProductNameSnapshot("Classic frame");
    line.setOrderedQuantity(5);
    when(purchaseOrders.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(order));
    when(purchaseOrderLines.findAll()).thenReturn(List.of(line));

    mockMvc.perform(get("/api/audit-logs").sessionAttr("userId", 2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].username").value("staff"))
        .andExpect(jsonPath("$[0].role").value("STAFF"))
        .andExpect(jsonPath("$[0].description").value(
            "Submitted restock request for Classic frame, quantity 2 (request #18)."))
        .andExpect(jsonPath("$[1].username").value("admin"))
        .andExpect(jsonPath("$[1].role").value("ADMIN"))
        .andExpect(jsonPath("$[1].description").value(
            "Created purchase order #24 for Frame supplier: Classic frame x 5."));
  }
}
