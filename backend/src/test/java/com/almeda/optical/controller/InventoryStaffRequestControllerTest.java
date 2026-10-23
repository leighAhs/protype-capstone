package com.almeda.optical.controller;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.InventoryStaffRequest;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.InventoryStaffRequestRepository;
import com.almeda.optical.repository.UserRepository;
import com.almeda.optical.service.AuthContext;
import com.almeda.optical.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InventoryStaffRequestControllerTest {
  private MockMvc mockMvc;
  private InventoryProductRepository products;
  private InventoryStaffRequestRepository requests;
  private UserService userService;

  @BeforeEach
  void setUp() {
    UserRepository users = mock(UserRepository.class);
    when(users.findById(1)).thenReturn(Optional.of(new User(1, "staff", "hash", "Staff", Role.STAFF)));
    when(users.findById(2)).thenReturn(Optional.of(new User(2, "admin", "hash", "Admin", Role.ADMIN)));
    when(users.findById(3)).thenReturn(Optional.of(new User(3, "owner", "hash", "Owner", Role.SUPER_ADMIN)));
    products = mock(InventoryProductRepository.class);
    requests = mock(InventoryStaffRequestRepository.class);
    userService = mock(UserService.class);
    when(requests.findAllByStatusOrderByCreatedAtDesc("NEW")).thenReturn(List.of());
    mockMvc = MockMvcBuilders.standaloneSetup(new InventoryStaffRequestController(
        new AuthContext(users), products, requests, userService)).build();
  }

  @Test
  void onlyStaffCanSubmitAndAdminsAndSuperAdminsCanViewRequests() throws Exception {
    mockMvc.perform(post("/api/inventory/requests").sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("""
                {"requestType":"RESTOCK","productId":9,"quantity":2,"note":"Please restock"}
                """))
        .andExpect(status().isForbidden());

    when(products.findById(9)).thenReturn(Optional.empty());
    mockMvc.perform(post("/api/inventory/requests").sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"requestType":"RESTOCK","productId":9,"quantity":2,"note":"Please restock"}
                """))
        .andExpect(status().isNotFound());
    verify(products).findById(9);

    mockMvc.perform(get("/api/inventory/requests").sessionAttr("userId", 1))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/inventory/requests").sessionAttr("userId", 2))
        .andExpect(status().isOk());
    mockMvc.perform(get("/api/inventory/requests").sessionAttr("userId", 3))
        .andExpect(status().isOk());
    verify(requests, times(2)).findAllByStatusOrderByCreatedAtDesc("NEW");
  }

  @Test
  void staffInventoryRequestsAreRecordedInTheAuditLog() throws Exception {
    InventoryProduct product = new InventoryProduct();
    product.setId(9);
    product.setName("Classic frame");
    product.setSku("FRM-9");
    when(products.findById(9)).thenReturn(Optional.of(product));
    when(requests.save(any())).thenAnswer(invocation -> {
      InventoryStaffRequest request = invocation.getArgument(0);
      ReflectionTestUtils.setField(request, "id", 1);
      ReflectionTestUtils.setField(request, "createdAt", LocalDateTime.now());
      return request;
    });

    mockMvc.perform(post("/api/inventory/requests").sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"requestType":"RESTOCK","productId":9,"quantity":2,"note":"Please restock"}
                """))
        .andExpect(status().isCreated());

    verify(userService).logActivity(1, "Submitted restock request for Classic frame, quantity 2 (request #1).");
  }
}
