package com.almeda.optical.controller;

import com.almeda.optical.repository.*;
import com.almeda.optical.service.*;
import com.almeda.optical.model.Customer;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InventoryRoutesTest {
  private MockMvc mockMvc;
  private InventoryPurchaseOrderRepository orders;
  private InventoryDamagedItemRepository damagedItems;
  private CustomerPrescriptionService customerPrescriptionService;
  private CustomerProfileService customerProfileService;
  private TransactionService transactionService;
  private TransactionRepository transactionRepository;
  private PendingTransactionRepository pendingTransactionRepository;
  private CustomerRepository customerRepository;
  private IprogSmsService iprogSmsService;
  private ApiController controller;

  @BeforeEach
  void setUp() {
    UserRepository users = mock(UserRepository.class);
    when(users.findById(1)).thenReturn(java.util.Optional.of(
        new User(1, "inventory-test", "unused", "Inventory Test", Role.STAFF)));
    AuthContext authContext = new AuthContext(users);
    orders = mock(InventoryPurchaseOrderRepository.class);
    damagedItems = mock(InventoryDamagedItemRepository.class);
    customerPrescriptionService = mock(CustomerPrescriptionService.class);
    customerProfileService = mock(CustomerProfileService.class);
    transactionService = mock(TransactionService.class);
    transactionRepository = mock(TransactionRepository.class);
    pendingTransactionRepository = mock(PendingTransactionRepository.class);
    customerRepository = mock(CustomerRepository.class);
    iprogSmsService = mock(IprogSmsService.class);
    when(pendingTransactionRepository.findAll()).thenReturn(java.util.List.of());
    when(orders.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(java.util.List.of());
    when(damagedItems.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(java.util.List.of());
    InventoryWorkflowService inventoryWorkflowService = new InventoryWorkflowService(
        mock(InventoryProductRepository.class),
        mock(InventoryMovementRepository.class),
        orders,
        mock(InventoryPurchaseOrderLineRepository.class),
        mock(InventoryPurchaseOrderReturnRepository.class),
        mock(InventoryReceiptRepository.class),
        damagedItems,
        mock(InventorySupplierReturnRepository.class));

    controller = new ApiController(authContext,
        customerRepository,
        null,
        null,
        transactionRepository,
        null,
        pendingTransactionRepository,
        null,
        null,
        inventoryWorkflowService,
        transactionService,
        customerPrescriptionService,
        customerProfileService,
        iprogSmsService);
    mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
  }

  @Test
  void purchaseOrdersRouteReturnsAnEmptyCollectionWhenThereAreNoOrders() throws Exception {
    mockMvc.perform(get("/api/inventory/purchase-orders").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));
    verify(orders).findAllByOrderByCreatedAtDescIdDesc();
  }

  @Test
  void damagedItemsRouteReturnsAnEmptyCollectionWhenThereAreNoDamageRecords() throws Exception {
    mockMvc.perform(get("/api/inventory/damaged-items").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));
    verify(damagedItems).findAllByOrderByCreatedAtDescIdDesc();
  }

  @Test
  void supplierReturnRouteIsRegisteredAndReachesTheWorkflowService() throws Exception {
    when(orders.findByIdForUpdate(9)).thenReturn(java.util.Optional.empty());

    mockMvc.perform(post("/api/inventory/purchase-orders/9/lines/9/returns")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"quantity":1,"idempotencyKey":"po-return-test"}
                """))
        .andExpect(status().isNotFound());

    verify(orders).findByIdForUpdate(9);
  }

  @Test
  void pendingOrderRemovalRouteRequiresAnExistingAuthenticatedOrder() throws Exception {
    when(orders.findByIdForUpdate(9)).thenReturn(java.util.Optional.empty());

    mockMvc.perform(delete("/api/inventory/purchase-orders/9").sessionAttr("userId", 1))
        .andExpect(status().isNotFound());

    verify(orders).findByIdForUpdate(9);
  }

  @Test
  void customerRecordRoutesRequireAnAuthenticatedUser() throws Exception {
    mockMvc.perform(get("/api/customers/7/prescription-history"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/customers/7")
            .contentType(APPLICATION_JSON)
            .content("""
                {"name":"Fictional Customer","age":28}
                """))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(get("/api/customers/7/purchase-history"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/customers/7/purchase-history")
            .contentType(APPLICATION_JSON)
            .content("""
                {"requestId":"history-fake1","date":"2020-01-01","lines":[]}
                """))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(customerPrescriptionService, customerProfileService, transactionService);
  }

  @Test
  void customerRecordRoutesServeAuthorizedStaffData() throws Exception {
    Customer customer = new Customer();
    customer.setId(7);
    customer.setName("Fictional Customer");
    when(customerProfileService.update(eq(7), any(), any())).thenReturn(customer);
    when(customerPrescriptionService.history(7)).thenReturn(java.util.List.of());
    when(transactionService.customerPurchaseHistory(7)).thenReturn(java.util.List.of());
    Transaction historical = new Transaction();
    historical.setTxnId("HIST-history-fake1");
    historical.setCustomerId(7);
    historical.setHistorical(true);
    when(transactionService.recordHistoricalPurchase(eq(7), any(), any())).thenReturn(historical);

    mockMvc.perform(get("/api/customers/7/prescription-history").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/customers/7")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"name":"Fictional Customer","age":28}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Fictional Customer"));

    mockMvc.perform(get("/api/customers/7/purchase-history").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));

    mockMvc.perform(post("/api/customers/7/purchase-history")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"requestId":"history-fake1","date":"2020-01-01","lines":[{"itemType":"ONLY FRAME","itemName":"Fictional frame","sku":"FRAME-TEST-01","quantity":1,"unitPrice":10}]}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.historical").value(true));

    verify(customerProfileService).update(eq(7), any(), any());
    verify(customerPrescriptionService).history(7);
    verify(transactionService).customerPurchaseHistory(7);
    verify(transactionService).recordHistoricalPurchase(eq(7), any(), any());
  }

  @Test
  void liveTransactionListingExcludesHistoricalCustomerRecords() throws Exception {
    Transaction live = new Transaction();
    live.setTxnId("TXN-live");
    Transaction historical = new Transaction();
    historical.setTxnId("HIST-history-fake1");
    historical.setHistorical(true);
    when(transactionRepository.findAll()).thenReturn(java.util.List.of(live, historical));

    mockMvc.perform(get("/api/transactions").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].txnId").value("TXN-live"));
  }

  @Test
  void customerNoteRoutePersistsTheNoteForARegularTransaction() throws Exception {
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-note");
    when(transactionRepository.findByTxnId("TXN-note")).thenReturn(java.util.Optional.of(transaction));
    when(transactionRepository.save(transaction)).thenReturn(transaction);

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .put("/api/transactions/TXN-note/customer-note")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"note":"Lens delivery delayed by one day.","sendSms":false}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.customerNote").value("Lens delivery delayed by one day."));

    verify(transactionRepository).save(transaction);
    org.junit.jupiter.api.Assertions.assertEquals(
        "Lens delivery delayed by one day.", transaction.getCustomerNote());
  }

  @Test
  void customerSmsUpdateDoesNotOverwriteTheInternalTransactionNote() throws Exception {
    Customer customer = new Customer();
    customer.setId(7);
    customer.setContactNumber("09123456789");
    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-note-sms");
    transaction.setCustomerId(7);
    transaction.setCustomerNote("Internal supplier delay.");
    when(transactionRepository.findByTxnId("TXN-note-sms"))
        .thenReturn(java.util.Optional.of(transaction));
    when(customerRepository.findById(7)).thenReturn(java.util.Optional.of(customer));
    when(iprogSmsService.sendCustomerUpdate("TXN-note-sms", "09123456789",
        "Your glasses will be ready tomorrow."))
        .thenReturn(new IprogSmsService.SendResult("QUEUED", "IPROG accepted the SMS for delivery."));

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .put("/api/transactions/TXN-note-sms/customer-note")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {"message":"Your glasses will be ready tomorrow.","sendSms":true}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.customerNote").value("Internal supplier delay."))
        .andExpect(header().string("X-SMS-Notification-Status", "QUEUED"));

    verify(transactionRepository, never()).save(any());
    verify(iprogSmsService).sendCustomerUpdate("TXN-note-sms", "09123456789",
        "Your glasses will be ready tomorrow.");
  }
}
