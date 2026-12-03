package com.almeda.optical.service;

import com.almeda.optical.model.*;
import com.almeda.optical.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class InventoryWorkflowServiceTest {
  private InventoryProductRepository products;
  private InventoryMovementRepository movements;
  private InventoryPurchaseOrderRepository orders;
  private InventoryPurchaseOrderLineRepository lines;
  private InventoryPurchaseOrderReturnRepository purchaseOrderReturns;
  private InventoryReceiptRepository receipts;
  private InventoryDamagedItemRepository damagedItems;
  private InventorySupplierReturnRepository supplierReturns;
  private UserActivityLogRepository activityLogs;
  private InventoryWorkflowService service;
  private InventoryProduct product;
  private final List<InventoryPurchaseOrderLine> orderLines = new ArrayList<>();
  private InventoryReceipt savedReceipt;
  private InventorySupplierReturn savedSupplierReturn;
  private InventoryPurchaseOrderReturn savedPurchaseOrderReturn;
  private InventoryDamagedItem damagedItem;
  private InventoryPurchaseOrder order;

  @BeforeEach
  void setUp() {
    products = mock(InventoryProductRepository.class);
    movements = mock(InventoryMovementRepository.class);
    orders = mock(InventoryPurchaseOrderRepository.class);
    lines = mock(InventoryPurchaseOrderLineRepository.class);
    purchaseOrderReturns = mock(InventoryPurchaseOrderReturnRepository.class);
    receipts = mock(InventoryReceiptRepository.class);
    damagedItems = mock(InventoryDamagedItemRepository.class);
    supplierReturns = mock(InventorySupplierReturnRepository.class);
    activityLogs = mock(UserActivityLogRepository.class);
    service = new InventoryWorkflowService(products, movements, orders, lines, purchaseOrderReturns, receipts,
        damagedItems, supplierReturns, activityLogs);

    product = new InventoryProduct();
    product.setId(7);
    product.setName("Classic frame");
    product.setSku("FRM-7");
    product.setCategory("Frames");
    product.setInStock(10);
    product.setCreatedAt(LocalDateTime.now());

    orderLines.clear();
    order = new InventoryPurchaseOrder();
    order.setStatus("Ordered");
    order.setCreatedAt(LocalDateTime.now());
    when(products.findById(7)).thenReturn(Optional.of(product));
    when(products.findByIdForUpdate(7)).thenReturn(Optional.of(product));
    when(products.save(any(InventoryProduct.class))).thenAnswer(call -> call.getArgument(0));
    when(products.existsBySkuIgnoreCaseAndIdNot(anyString(), anyInt())).thenReturn(false);
    when(products.saveAndFlush(any(InventoryProduct.class))).thenAnswer(call -> call.getArgument(0));
    when(orders.saveAndFlush(any(InventoryPurchaseOrder.class))).thenAnswer(call -> {
      InventoryPurchaseOrder saved = call.getArgument(0);
      setField(saved, "id", 11);
      order = saved;
      return saved;
    });
    when(orders.findByIdForUpdate(11)).thenAnswer(call -> Optional.of(order));
    when(orders.findById(11)).thenAnswer(call -> Optional.of(order));
    when(orders.save(any(InventoryPurchaseOrder.class))).thenAnswer(call -> call.getArgument(0));
    when(lines.save(any(InventoryPurchaseOrderLine.class))).thenAnswer(call -> {
      InventoryPurchaseOrderLine line = call.getArgument(0);
      if (line.getId() == null) setField(line, "id", 21);
      if (!orderLines.contains(line)) orderLines.add(line);
      return line;
    });
    when(lines.findAllByPurchaseOrderIdOrderById(11)).thenAnswer(call -> orderLines);
    when(lines.findByIdForUpdate(21)).thenAnswer(call -> orderLines.stream().filter(line -> line.getId().equals(21)).findFirst());
    when(lines.findById(21)).thenAnswer(call -> orderLines.stream().filter(line -> line.getId().equals(21)).findFirst());
    when(receipts.findByIdempotencyKey(any())).thenAnswer(call ->
        savedReceipt != null && savedReceipt.getIdempotencyKey().equals(call.getArgument(0))
            ? Optional.of(savedReceipt) : Optional.empty());
    when(receipts.findByIdempotencyKeyForUpdate(any())).thenReturn(Optional.empty());
    when(receipts.save(any(InventoryReceipt.class))).thenAnswer(call -> {
      savedReceipt = call.getArgument(0);
      return savedReceipt;
    });
    when(purchaseOrderReturns.findByIdempotencyKey(any())).thenAnswer(call ->
        savedPurchaseOrderReturn != null && savedPurchaseOrderReturn.getIdempotencyKey().equals(call.getArgument(0))
            ? Optional.of(savedPurchaseOrderReturn) : Optional.empty());
    when(purchaseOrderReturns.findByIdempotencyKeyForUpdate(any())).thenReturn(Optional.empty());
    when(purchaseOrderReturns.save(any(InventoryPurchaseOrderReturn.class))).thenAnswer(call -> {
      savedPurchaseOrderReturn = call.getArgument(0);
      return savedPurchaseOrderReturn;
    });
    when(damagedItems.saveAndFlush(any(InventoryDamagedItem.class))).thenAnswer(call -> {
      damagedItem = call.getArgument(0);
      setField(damagedItem, "id", 31);
      return damagedItem;
    });
    when(damagedItems.findByIdForUpdate(31)).thenAnswer(call -> Optional.ofNullable(damagedItem));
    when(damagedItems.findById(31)).thenAnswer(call -> Optional.ofNullable(damagedItem));
    when(damagedItems.save(any(InventoryDamagedItem.class))).thenAnswer(call -> call.getArgument(0));
    when(damagedItems.sumRemainingByProductId(7)).thenAnswer(call ->
        damagedItem == null ? 0L : damagedItem.getRemainingQuantity().longValue());
    when(damagedItems.sumStockCountedRemainingByProductId(7)).thenAnswer(call ->
        damagedItem == null || !damagedItem.isStockCounted()
            ? 0L : damagedItem.getRemainingQuantity().longValue());
    when(supplierReturns.findByIdempotencyKey(any())).thenAnswer(call ->
        savedSupplierReturn != null && savedSupplierReturn.getIdempotencyKey().equals(call.getArgument(0))
            ? Optional.of(savedSupplierReturn) : Optional.empty());
    when(supplierReturns.findByIdempotencyKeyForUpdate(any())).thenReturn(Optional.empty());
    when(supplierReturns.save(any(InventorySupplierReturn.class))).thenAnswer(call -> {
      savedSupplierReturn = call.getArgument(0);
      return savedSupplierReturn;
    });
  }

  @Test
  void placingOrderDoesNotChangeStockAndPartialReceiptIsIdempotent() {
    var created = service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(
        "Supplier", "INV-55", null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 5))), 4);

    assertEquals("Ordered", created.status());
    assertEquals(10, product.getInStock());
    assertEquals(0, created.lines().get(0).receivedQuantity());
    verify(activityLogs).save(argThat(log -> log.getUserId() == 4
        && log.getActivityType().equals("INVENTORY")
        && log.getActivityDescription().contains("Created purchase order #11 for Supplier: Classic frame x 5.")));

    var afterReceipt = service.recordReceipt(11, 21, 2, "receipt-11-21-0-2", 4);
    assertEquals("Partially Received", afterReceipt.status());
    assertEquals(12, product.getInStock());
    assertEquals(2, afterReceipt.lines().get(0).receivedQuantity());
    verify(movements).save(argThat(movement -> movement.getMovementType().equals("PO_RECEIPT")
        && movement.getQuantity() == 2 && movement.getQuantityBefore() == 10
        && movement.getQuantityAfter() == 12 && movement.getUserId() == 4
        && movement.getSkuSnapshot().equals("FRM-7")));

    var repeated = service.recordReceipt(11, 21, 2, "receipt-11-21-0-2", 4);
    assertEquals(12, product.getInStock());
    assertEquals(2, repeated.lines().get(0).receivedQuantity());
    verify(movements, times(1)).save(any(InventoryMovement.class));

    var fullyReceived = service.recordReceipt(11, 21, 3, "receipt-11-21-2-3", 4);
    assertEquals("Received", fullyReceived.status());
    assertEquals(15, product.getInStock());
    assertEquals(5, fullyReceived.lines().get(0).receivedQuantity());
  }

  @Test
  void cancelsOrderWithNoReceivedQuantity() {
    service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 2))), 4);

    var cancelled = service.cancelPurchaseOrder(11, 4);

    assertEquals("Cancelled", cancelled.status());
    assertEquals(10, product.getInStock());
    assertEquals(2, cancelled.lines().get(0).remainingQuantity());
    assertEquals(2, cancelled.lines().get(0).cancelledQuantity());
    verify(orders).save(order);
    verify(activityLogs).save(argThat(log -> log.getUserId() == 4
        && log.getActivityDescription().contains("Cancelled purchase order PO-11")));
  }

  @Test
  void cancelsUnreceivedRemainderOfPartiallyReceivedOrderWithoutChangingReceivedStock() {
    service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 5))), 4);
    orderLines.get(0).setReceivedQuantity(3);
    order.setStatus("Legacy pending status");
    product.setInStock(13);

    var cancelled = service.cancelPurchaseOrder(11, 4);

    assertEquals("Cancelled", cancelled.status());
    assertEquals(5, cancelled.lines().get(0).orderedQuantity());
    assertEquals(3, cancelled.lines().get(0).receivedQuantity());
    assertEquals(2, cancelled.lines().get(0).cancelledQuantity());
    assertEquals(2, cancelled.lines().get(0).remainingQuantity());
    assertEquals(13, product.getInStock());
    verify(orders).save(order);
  }

  @Test
  void purchaseOrderHistoryShowsNoCancelledQuantityForAnOpenPartialReceipt() {
    service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 5))), 4);
    orderLines.get(0).setReceivedQuantity(3);
    when(orders.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(order));

    var history = service.purchaseOrders();

    assertEquals(0, history.get(0).lines().get(0).cancelledQuantity());
    assertEquals(3, history.get(0).lines().get(0).receivedQuantity());
  }

  @Test
  void rejectsCancellationWhenNoUnreceivedQuantityRemains() {
    service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 2))), 4);
    orderLines.get(0).setReceivedQuantity(2);
    order.setStatus("Received");

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.cancelPurchaseOrder(11, 4));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(10, product.getInStock());
    verify(orders, never()).save(order);
  }

  @Test
  void rejectsReceiptOverOrderedQuantityWithoutStockMutation() {
    service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 2))), 4);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.recordReceipt(11, 21, 3, "over-receipt", 4));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(10, product.getInStock());
    verifyNoInteractions(movements);
    verify(receipts, never()).save(any(InventoryReceipt.class));
  }

  @Test
  void duplicateSkuLinesAreCombinedAndSupplierReturnsUpdateStockAndStatusIdempotently() {
    var created = service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 2),
            new InventoryWorkflowService.PurchaseOrderLineInput(7, 3))), 4);

    assertEquals(1, created.lines().size());
    assertEquals(5, created.lines().get(0).orderedQuantity());
    assertEquals("Requested", created.lines().get(0).status());
    ResponseStatusException unreceivedReturn = assertThrows(ResponseStatusException.class,
        () -> service.returnPurchaseOrderLine(11, 21, 1, "return-before-receipt", 4));
    assertEquals(409, unreceivedReturn.getStatusCode().value());
    assertEquals(10, product.getInStock());
    service.recordReceipt(11, 21, 5, "receipt-all-five", 4);

    var partialReturn = service.returnPurchaseOrderLine(11, 21, 2, "return-two", 4);
    assertEquals(13, product.getInStock());
    assertEquals(2, partialReturn.lines().get(0).returnedQuantity());
    assertEquals("Partially Returned", partialReturn.lines().get(0).status());
    assertEquals("Partially Returned", partialReturn.status());
    verify(movements).save(argThat(movement -> movement.getMovementType().equals("PO_RETURN")
        && movement.getQuantity() == -2 && movement.getQuantityBefore() == 15
        && movement.getQuantityAfter() == 13));

    service.returnPurchaseOrderLine(11, 21, 2, "return-two", 4);
    assertEquals(13, product.getInStock());
    verify(movements, times(1)).save(argThat(movement -> movement.getMovementType().equals("PO_RETURN")));

    var fullReturn = service.returnPurchaseOrderLine(11, 21, 3, "return-three", 4);
    assertEquals(10, product.getInStock());
    assertEquals(5, fullReturn.lines().get(0).returnedQuantity());
    assertEquals("Returned", fullReturn.lines().get(0).status());
    assertEquals("Returned", fullReturn.status());
  }

  @Test
  void damageQuarantinesSellableUnitsAndPhysicalStockDropsOnlyWhenSupplierAcceptsReturn() {
    var damaged = service.recordDamage(7, 3, "Cracked", 4);
    assertEquals(10, product.getInStock());
    assertEquals(3, damaged.remainingQuantity());
    assertTrue(damaged.stockCounted());
    verify(movements).save(argThat(movement -> movement.getMovementType().equals("DAMAGE")
        && movement.getQuantity() == -3 && movement.getQuantityBefore() == 10
        && movement.getQuantityAfter() == 7 && movement.getDamagedQuantityBefore() == 0
        && movement.getDamagedQuantityAfter() == 3 && movement.getUserId() == 4));
    verify(activityLogs).save(argThat(log -> log.getUserId() == 4
        && log.getActivityType().equals("INVENTORY")
        && log.getActivityDescription().contains("Marked damaged: Classic frame (SKU FRM-7), quantity 3")));

    var returned = service.returnToSupplier(31, 2, "supplier-return-31-3-2", 4);
    assertEquals(8, product.getInStock());
    assertEquals(1, returned.remainingQuantity());
    verify(movements).save(argThat(movement -> movement.getMovementType().equals("SUPPLIER_RETURN")
        && movement.getQuantity() == -2 && movement.getQuantityBefore() == 7
        && movement.getQuantityAfter() == 7 && movement.getDamagedQuantityBefore() == 3
        && movement.getDamagedQuantityAfter() == 1 && movement.getUserId() == 4));
    verify(activityLogs).save(argThat(log -> log.getUserId() == 4
        && log.getActivityDescription().contains("Returned damaged item to supplier")));

    service.returnToSupplier(31, 2, "supplier-return-31-3-2", 4);
    assertEquals(1, damagedItem.getRemainingQuantity());
    assertEquals(8, product.getInStock());
    verify(movements, times(2)).save(any(InventoryMovement.class));
  }

  @Test
  void removingDamagedItemWritesOffRemainingQuantityAndRecordsMovement() {
    service.recordDamage(7, 3, "Cracked", 4);

    var removed = service.removeDamagedItem(31, 4);

    assertEquals(0, removed.remainingQuantity());
    assertEquals(7, product.getInStock());
    verify(movements).save(argThat(movement -> movement.getMovementType().equals("DAMAGE_DISPOSAL")
        && movement.getQuantity() == -3 && movement.getQuantityBefore() == 7
        && movement.getQuantityAfter() == 7 && movement.getDamagedQuantityBefore() == 3
        && movement.getDamagedQuantityAfter() == 0 && movement.getUserId() == 4));
  }

  @Test
  void cancellingDamagedSupplierReturnKeepsUnitsQuarantined() {
    service.recordDamage(7, 3, "Cracked", 4);

    var cancelled = service.cancelDamagedItemReturn(31, 4);

    assertEquals(3, cancelled.remainingQuantity());
    assertEquals(3, cancelled.returnCancelledQuantity());
    assertEquals(10, product.getInStock());
    verify(movements, times(1)).save(any(InventoryMovement.class));
  }

  @Test
  void cancellingPurchaseOrderSupplierReturnKeepsReceivedUnitsInStock() {
    service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 2))), 4);
    service.recordReceipt(11, 21, 1, "receipt-for-return-cancel", 4);

    var cancelled = service.cancelPurchaseOrderLineReturn(11, 21, 4);

    assertEquals(1, cancelled.lines().get(0).receivedQuantity());
    assertEquals(0, cancelled.lines().get(0).returnedQuantity());
    assertEquals(1, cancelled.lines().get(0).returnCancelledQuantity());
    assertEquals(11, product.getInStock());
  }

  @Test
  void cancelledPurchaseOrderCanReturnOnlyReceivedStockWithoutChangingCancelledStatus() {
    service.createPurchaseOrder(new InventoryWorkflowService.PurchaseOrderInput(null, null, null,
        List.of(new InventoryWorkflowService.PurchaseOrderLineInput(7, 2))), 4);
    service.recordReceipt(11, 21, 1, "receipt-before-po-cancel", 4);
    service.cancelPurchaseOrder(11, 4);

    var returned = service.returnPurchaseOrderLine(11, 21, 1, "return-after-po-cancel", 4);

    assertEquals("Cancelled", returned.status());
    assertEquals(1, returned.lines().get(0).returnedQuantity());
    assertEquals(0, returned.lines().get(0).returnCancelledQuantity());
    assertEquals(10, product.getInStock());
  }

  @Test
  void cancelledDamagedReturnCannotBeSubmittedAsASupplierReturn() {
    service.recordDamage(7, 3, "Cracked", 4);
    service.cancelDamagedItemReturn(31, 4);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.returnToSupplier(31, 1, "return-after-cancel", 4));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(3, damagedItem.getRemainingQuantity());
    assertEquals(3, damagedItem.getReturnCancelledQuantity());
    assertEquals(10, product.getInStock());
  }

  @Test
  void rejectsSupplierReturnLargerThanRemainingDamagedQuantity() {
    service.recordDamage(7, 3, "Cracked", 4);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.returnToSupplier(31, 4, "excessive-return", 4));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(10, product.getInStock());
    assertEquals(3, damagedItem.getRemainingQuantity());
    verify(supplierReturns, never()).save(any(InventorySupplierReturn.class));
    verify(movements, times(1)).save(any(InventoryMovement.class));
  }

  @Test
  void productDetailEditDoesNotChangeSellableStockAndRejectsDuplicateSku() {
    InventoryProduct edited = service.updateProduct(7, "Updated frame", "frm-new", "Frames");

    assertEquals("Updated frame", edited.getName());
    assertEquals("frm-new", edited.getSku());
    assertEquals(10, edited.getInStock());

    when(products.existsBySkuIgnoreCaseAndIdNot("FRM-OLD", 7)).thenReturn(true);
    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.updateProduct(7, "Updated frame", "FRM-OLD", "Frames"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(10, product.getInStock());
  }

  @Test
  void rejectsDamageAndSupplierReturnBeyondTheirAvailableBalances() {
    ResponseStatusException excessiveDamage = assertThrows(ResponseStatusException.class,
        () -> service.recordDamage(7, 11, null, 4));
    assertEquals(409, excessiveDamage.getStatusCode().value());
    assertEquals(10, product.getInStock());
    verifyNoInteractions(movements);
  }

  @Test
  void damagedUnitsAreNotCountedTwiceWhenRecordingAdditionalDamage() {
    service.recordDamage(7, 6, "Cracked", 4);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> service.recordDamage(7, 5, "Cracked", 4));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(10, product.getInStock());
    assertEquals(6, damagedItem.getRemainingQuantity());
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
