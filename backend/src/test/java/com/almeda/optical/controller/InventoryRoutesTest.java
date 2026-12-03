package com.almeda.optical.controller;

import com.almeda.optical.repository.*;
import com.almeda.optical.service.*;
import com.almeda.optical.model.Customer;
import com.almeda.optical.model.InventoryDamagedItem;
import com.almeda.optical.model.InventoryMovement;
import com.almeda.optical.model.InventoryPurchaseOrder;
import com.almeda.optical.model.InventoryPurchaseOrderLine;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionBackjob;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InventoryRoutesTest {
  private MockMvc mockMvc;
  private InventoryPurchaseOrderRepository orders;
  private InventoryPurchaseOrderLineRepository lines;
  private InventoryDamagedItemRepository damagedItems;
  private CustomerPrescriptionService customerPrescriptionService;
  private CustomerProfileService customerProfileService;
  private TransactionService transactionService;
  private TransactionBackjobService transactionBackjobService;
  private TransactionRepository transactionRepository;
  private PendingTransactionRepository pendingTransactionRepository;
  private CustomerRepository customerRepository;
  private IprogSmsService iprogSmsService;
  private InventoryProductRepository products;
  private InventoryService inventoryService;
  private InventoryMovementRepository movements;
  private UserRepository users;
  private InventoryWorkflowService inventoryWorkflowService;
  private AdminDataResetService adminDataResetService;
  private ApiController controller;

  @BeforeEach
  void setUp() {
    users = mock(UserRepository.class);
    when(users.findById(1)).thenReturn(java.util.Optional.of(
        new User(1, "inventory-test", "unused", "Inventory Test", Role.ADMIN)));
    when(users.findById(2)).thenReturn(java.util.Optional.of(
        new User(2, "staff-test", "unused", "Staff Test", Role.STAFF)));
    when(users.findById(3)).thenReturn(java.util.Optional.of(
        new User(3, "cashier-test", "unused", "Cashier Test", Role.CASHIER)));
    when(users.findById(4)).thenReturn(java.util.Optional.of(
        new User(4, "super-admin-test", "unused", "Super Admin Test", Role.SUPER_ADMIN)));
    when(users.findAll()).thenReturn(java.util.List.of(
        new User(1, "inventory-test", "unused", "Inventory Test", Role.ADMIN),
        new User(3, "cashier-test", "unused", "Cashier Test", Role.CASHIER)));
    AuthContext authContext = new AuthContext(users);
    orders = mock(InventoryPurchaseOrderRepository.class);
    lines = mock(InventoryPurchaseOrderLineRepository.class);
    damagedItems = mock(InventoryDamagedItemRepository.class);
    customerPrescriptionService = mock(CustomerPrescriptionService.class);
    customerProfileService = mock(CustomerProfileService.class);
    transactionService = mock(TransactionService.class);
    transactionBackjobService = mock(TransactionBackjobService.class);
    transactionRepository = mock(TransactionRepository.class);
    pendingTransactionRepository = mock(PendingTransactionRepository.class);
    customerRepository = mock(CustomerRepository.class);
    products = mock(InventoryProductRepository.class);
    inventoryService = mock(InventoryService.class);
    movements = mock(InventoryMovementRepository.class);
    iprogSmsService = mock(IprogSmsService.class);
    adminDataResetService = mock(AdminDataResetService.class);
    when(pendingTransactionRepository.findAll()).thenReturn(java.util.List.of());
    when(transactionRepository.findAll()).thenReturn(java.util.List.of());
    when(orders.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(java.util.List.of());
    when(damagedItems.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(java.util.List.of());
    inventoryWorkflowService = new InventoryWorkflowService(
        mock(InventoryProductRepository.class),
        mock(InventoryMovementRepository.class),
        orders,
        lines,
        mock(InventoryPurchaseOrderReturnRepository.class),
        mock(InventoryReceiptRepository.class),
        damagedItems,
        mock(InventorySupplierReturnRepository.class),
        mock(UserActivityLogRepository.class));

    controller = new ApiController(authContext,
        customerRepository,
        users,
        products,
        movements,
        transactionRepository,
        null,
        pendingTransactionRepository,
        null,
        inventoryService,
        inventoryWorkflowService,
        transactionService,
        transactionBackjobService,
        customerPrescriptionService,
        customerProfileService,
        iprogSmsService,
        adminDataResetService);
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
  void superAdminCanAccessPendingOrderAndDamagedItemRoutes() throws Exception {
    mockMvc.perform(get("/api/inventory/purchase-orders").sessionAttr("userId", 4))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));

    mockMvc.perform(get("/api/inventory/damaged-items").sessionAttr("userId", 4))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));

    verify(orders).findAllByOrderByCreatedAtDescIdDesc();
    verify(damagedItems).findAllByOrderByCreatedAtDescIdDesc();
  }

  @Test
  void backjobRoutesAreAdminOnlyAndSupportMarkingAnItemFixed() throws Exception {
    when(transactionBackjobService.findAll()).thenReturn(java.util.List.of());
    mockMvc.perform(get("/api/transactions/backjobs").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));
    mockMvc.perform(get("/api/transactions/backjobs").sessionAttr("userId", 2))
        .andExpect(status().isForbidden());

    TransactionBackjob fixedBackjob = new TransactionBackjob();
    fixedBackjob.setId(8);
    fixedBackjob.setStatus("FIXED");
    fixedBackjob.setFixedAt(java.time.LocalDateTime.now());
    when(transactionBackjobService.markFixed(8)).thenReturn(fixedBackjob);

    mockMvc.perform(put("/api/transactions/backjobs/8/fix").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(8))
        .andExpect(jsonPath("$.status").value("FIXED"));
  }

  @Test
  void adminsCanCreateBackjobsFromTransactionLines() throws Exception {
    TransactionBackjob backjob = new TransactionBackjob();
    backjob.setId(8);
    backjob.setTxnId("TXN-8");
    backjob.setStatus("PENDING");
    when(transactionService.recordBackjob(eq("TXN-8"), any(TransactionService.BackjobRequest.class)))
        .thenReturn(backjob);

    mockMvc.perform(post("/api/transactions/TXN-8/backjobs")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("{\"lineId\":7,\"quantity\":1,\"needsRepair\":true,\"notes\":\"Adjust the frame\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.backjob.id").value(8))
        .andExpect(jsonPath("$.backjob.txnId").value("TXN-8"));

    mockMvc.perform(post("/api/transactions/TXN-8/backjobs")
            .sessionAttr("userId", 2)
            .contentType(APPLICATION_JSON)
            .content("{\"lineId\":7,\"quantity\":1}"))
        .andExpect(status().isForbidden());

    verify(transactionService, times(1))
        .recordBackjob(eq("TXN-8"), any(TransactionService.BackjobRequest.class));
  }

  @Test
  void superAdminCanCancelSupplierReturnsWithoutWritingOffInventory() throws Exception {
    InventoryDamagedItem damagedItem = new InventoryDamagedItem();
    setField(damagedItem, "id", 31);
    damagedItem.setInventoryProductId(7);
    damagedItem.setSkuSnapshot("FRM-7");
    damagedItem.setProductNameSnapshot("Classic frame");
    damagedItem.setQuantity(3);
    damagedItem.setRemainingQuantity(3);
    damagedItem.setReturnCancelledQuantity(0);
    damagedItem.setStockCounted(true);
    damagedItem.setNotes("Cracked");
    damagedItem.setCreatedAt(java.time.LocalDateTime.now());
    when(damagedItems.findByIdForUpdate(31)).thenReturn(java.util.Optional.of(damagedItem));
    when(damagedItems.save(any())).thenAnswer(call -> call.getArgument(0));

    InventoryPurchaseOrder order = new InventoryPurchaseOrder();
    setField(order, "id", 11);
    order.setReference("PO-11");
    order.setStatus("Partially Received");
    order.setCreatedAt(java.time.LocalDateTime.now());
    when(orders.findByIdForUpdate(11)).thenReturn(java.util.Optional.of(order));

    InventoryPurchaseOrderLine line = new InventoryPurchaseOrderLine();
    setField(line, "id", 21);
    line.setPurchaseOrderId(11);
    line.setInventoryProductId(7);
    line.setSkuSnapshot("FRM-7");
    line.setProductNameSnapshot("Classic frame");
    line.setOrderedQuantity(2);
    line.setReceivedQuantity(1);
    line.setReturnedQuantity(0);
    line.setReturnCancelledQuantity(0);
    when(orders.findById(11)).thenReturn(java.util.Optional.of(order));
    when(lines.findByIdForUpdate(21)).thenReturn(java.util.Optional.of(line));
    when(lines.findAllByPurchaseOrderIdOrderById(11)).thenReturn(java.util.List.of(line));
    when(lines.save(any())).thenAnswer(call -> call.getArgument(0));

    mockMvc.perform(post("/api/inventory/damaged-items/31/supplier-returns/cancel")
            .sessionAttr("userId", 4))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.remainingQuantity").value(3))
        .andExpect(jsonPath("$.returnCancelledQuantity").value(3));

    mockMvc.perform(post("/api/inventory/purchase-orders/11/lines/21/returns/cancel")
            .sessionAttr("userId", 4))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lines[0].returnCancelledQuantity").value(1));

    verify(damagedItems).save(damagedItem);
    verify(lines).save(line);
  }

  @Test
  void cashierCanViewTransactionRecordsButCannotManageInventory() throws Exception {
    mockMvc.perform(get("/api/transactions").sessionAttr("userId", 3))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));

    mockMvc.perform(get("/api/inventory/purchase-orders").sessionAttr("userId", 3))
        .andExpect(status().isForbidden());

    verify(transactionRepository).findAll();
    verify(orders, never()).findAllByOrderByCreatedAtDescIdDesc();
  }

  @Test
  void cashierCannotChangeTransactionStatus() throws Exception {
    mockMvc.perform(put("/api/transactions/TXN-cashier/item-status")
            .sessionAttr("userId", 3)
            .contentType(APPLICATION_JSON)
            .content("{\"itemStatus\":\"Ready\"}"))
        .andExpect(status().isForbidden());

    verifyNoInteractions(transactionService);
  }

  @Test
  void stockMovementHistoryResolvesUserIdToTheAccountName() throws Exception {
    when(inventoryService.history(9)).thenReturn(java.util.List.of(new InventoryMovement(
        9, null, 3, "DAMAGE", -1, 10, 9, "Marked damaged", java.time.LocalDateTime.now())));

    mockMvc.perform(get("/api/inventory/9/movements").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].userId").value(3))
        .andExpect(jsonPath("$[0].userDisplayName").value("Cashier Test"))
        .andExpect(jsonPath("$[0].userUsername").value("cashier-test"))
        .andExpect(jsonPath("$[0].userRole").value("CASHIER"));
  }

  @Test
  void stockMovementHistoryKeepsUnresolvableActorIdWhenAccountIsUnavailable() throws Exception {
    when(inventoryService.history(10)).thenReturn(java.util.List.of(new InventoryMovement(
        10, null, 99, "SALE", -1, 5, 4, "POS sale", java.time.LocalDateTime.now())));

    mockMvc.perform(get("/api/inventory/10/movements").sessionAttr("userId", 1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].userId").value(99))
        .andExpect(jsonPath("$[0].userDisplayName").value(org.hamcrest.Matchers.nullValue()));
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
  void customerRegistrationStoresAllPrescriptionFields() throws Exception {
    when(customerProfileService.validate(any())).thenAnswer(call -> call.getArgument(0));
    when(customerRepository.save(any())).thenAnswer(call -> call.getArgument(0));

    mockMvc.perform(post("/api/customers")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("""
                {
                  "name":"Fictional Customer",
                  "prescriptionOd":"-1.50 / -0.25 x 180",
                  "prescriptionOs":"-1.25 / -0.50 x 175",
                  "prescriptionOdAstigmatism":"-0.25 x 180",
                  "prescriptionOsAstigmatism":"-0.50 x 175",
                  "readingPower":"+1.00",
                  "pd":"63mm"
                }
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.prescriptionOd").value("-1.50 / -0.25 x 180"))
        .andExpect(jsonPath("$.prescriptionOs").value("-1.25 / -0.50 x 175"))
        .andExpect(jsonPath("$.prescriptionOdAstigmatism").value("-0.25 x 180"))
        .andExpect(jsonPath("$.prescriptionOsAstigmatism").value("-0.50 x 175"))
        .andExpect(jsonPath("$.readingPower").value("+1.00"))
        .andExpect(jsonPath("$.pd").value("63mm"));

    verify(customerPrescriptionService).recordInitial(any(Customer.class), any(User.class));
  }

  @Test
  void bulkDataResetRequiresSuperAdminAndTheirPassword() throws Exception {
    mockMvc.perform(delete("/api/customers")
            .sessionAttr("userId", 1)
            .contentType(APPLICATION_JSON)
            .content("{\"password\":\"admin-password\"}"))
        .andExpect(status().isForbidden());

    mockMvc.perform(delete("/api/inventory")
            .sessionAttr("userId", 4)
            .contentType(APPLICATION_JSON)
            .content("{\"password\":\"wrong-password\"}"))
        .andExpect(status().isForbidden());

    verifyNoInteractions(adminDataResetService);
  }

  @Test
  void superAdminCanResetCustomersAndInventoryAfterPasswordConfirmation() throws Exception {
    when(users.findById(4)).thenReturn(java.util.Optional.of(
        new User(4, "super-admin-test", com.almeda.optical.service.PasswordHasher.hash("owner-password"),
            "Super Admin Test", Role.SUPER_ADMIN)));
    when(adminDataResetService.deleteAllCustomers(any())).thenReturn(12);
    when(adminDataResetService.deleteAllInventory(any())).thenReturn(8);

    mockMvc.perform(delete("/api/customers")
            .sessionAttr("userId", 4)
            .contentType(APPLICATION_JSON)
            .content("{\"password\":\"owner-password\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deletedCount").value(12));

    mockMvc.perform(delete("/api/inventory")
            .sessionAttr("userId", 4)
            .contentType(APPLICATION_JSON)
            .content("{\"password\":\"owner-password\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deletedCount").value(8));

    verify(adminDataResetService).deleteAllCustomers(any());
    verify(adminDataResetService).deleteAllInventory(any());
  }

  @Test
  void customerRecordRoutesServeAuthorizedAdminData() throws Exception {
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

  @Test
  void staffCanOnlyReadInventoryAndCannotViewOperationalOrSalesData() throws Exception {
    when(products.findAll()).thenReturn(java.util.List.of());

    mockMvc.perform(get("/api/inventory").sessionAttr("userId", 2))
        .andExpect(status().isOk())
        .andExpect(content().json("[]"));

    mockMvc.perform(get("/api/inventory/purchase-orders").sessionAttr("userId", 2))
        .andExpect(status().isForbidden());

    mockMvc.perform(get("/api/transactions").sessionAttr("userId", 2))
        .andExpect(status().isForbidden());
  }

  private static void setField(Object target, String fieldName, Object value) {
    try {
      var field = target.getClass().getDeclaredField(fieldName);
      field.setAccessible(true);
      field.set(target, value);
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
  }
}
