package com.almeda.optical.service;

import com.almeda.optical.model.InventoryMovement;
import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.repository.InventoryDamagedItemRepository;
import com.almeda.optical.repository.InventoryMovementRepository;
import com.almeda.optical.repository.InventoryProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class InventoryServiceTest {
  private InventoryProductRepository productRepository;
  private InventoryMovementRepository movementRepository;
  private InventoryDamagedItemRepository damagedItemRepository;
  private InventoryService inventoryService;

  @BeforeEach
  void setUp() {
    productRepository = mock(InventoryProductRepository.class);
    movementRepository = mock(InventoryMovementRepository.class);
    damagedItemRepository = mock(InventoryDamagedItemRepository.class);
    when(damagedItemRepository.sumRemainingByProductId(anyInt())).thenReturn(0L);
    when(damagedItemRepository.sumStockCountedRemainingByProductId(anyInt())).thenReturn(0L);
    inventoryService = new InventoryService(productRepository, movementRepository, damagedItemRepository);
  }

  @Test
  void persistsOpeningQuantityAndAuditsIt() {
    when(productRepository.existsBySkuIgnoreCase("FRM-NEW")).thenReturn(false);
    when(productRepository.saveAndFlush(any(InventoryProduct.class))).thenAnswer(invocation -> {
      InventoryProduct product = invocation.getArgument(0);
      product.setId(12);
      return product;
    });

    InventoryProduct created = inventoryService.create("Frame", " FRM-NEW ", "Frames", 8, 4);

    assertEquals(8, created.getInStock());
    assertEquals("FRM-NEW", created.getSku());
    verify(movementRepository).save(argThat(movement -> movement.getMovementType().equals("OPENING")
        && movement.getQuantity() == 8 && movement.getQuantityBefore() == 0
        && movement.getQuantityAfter() == 8 && movement.getUserId() == 4
        && movement.getSkuSnapshot().equals("FRM-NEW")));
  }

  @Test
  void rejectsDuplicateSkuWithoutCreatingProductOrMovement() {
    when(productRepository.existsBySkuIgnoreCase("frm-old")).thenReturn(true);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> inventoryService.create("Frame", " frm-old ", "Frames", 8, 4));

    assertEquals(409, exception.getStatusCode().value());
    verify(productRepository, never()).saveAndFlush(any(InventoryProduct.class));
    verifyNoInteractions(movementRepository);
  }

  @Test
  void rejectsOversellWithoutChangingStockOrWritingMovement() {
    InventoryProduct product = product(3);
    when(productRepository.findByIdForUpdate(2)).thenReturn(Optional.of(product));

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> inventoryService.deductForSale(2, 4, "test", 10, 1));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(3, product.getInStock());
    verify(productRepository, never()).save(any());
    verifyNoInteractions(movementRepository);
  }

  @Test
  void cancellationRestoresStockAndRecordsACancelMovement() {
    InventoryProduct product = product(3);
    when(productRepository.findByIdForUpdate(2)).thenReturn(Optional.of(product));
    when(productRepository.save(any(InventoryProduct.class))).thenAnswer(invocation -> invocation.getArgument(0));

    InventoryProduct restored = inventoryService.restoreCancelledSale(2, 2, "Sale cancelled TXN-test", 10, 4);

    assertEquals(5, restored.getInStock());
    verify(movementRepository).save(argThat(movement -> movement.getMovementType().equals("CANCEL")
        && movement.getQuantity() == 2 && movement.getQuantityBefore() == 3
        && movement.getQuantityAfter() == 5 && movement.getUserId() == 4));
  }

  @Test
  void preventsSalesOfDamagedUnitsThatRemainInPhysicalStock() {
    InventoryProduct product = product(10);
    when(productRepository.findByIdForUpdate(2)).thenReturn(Optional.of(product));
    when(damagedItemRepository.sumStockCountedRemainingByProductId(2)).thenReturn(4L);

    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> inventoryService.deductForSale(2, 7, "test", 10, 1));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(10, product.getInStock());
    verify(productRepository, never()).save(any());
    verifyNoInteractions(movementRepository);
  }

  @Test
  void rejectsNegativeOpeningQuantityWithoutSavingProductOrMovement() {
    ResponseStatusException exception = assertThrows(ResponseStatusException.class,
        () -> inventoryService.create("Frame", "FRM-NEG", "Frames", -1, 4));

    assertEquals(400, exception.getStatusCode().value());
    verify(productRepository, never()).saveAndFlush(any(InventoryProduct.class));
    verifyNoInteractions(movementRepository);
  }

  @Test
  void damagedReturnIsAuditedWithoutIncreasingSellableStock() {
    InventoryProduct product = product(2);
    when(productRepository.findByIdForUpdate(2)).thenReturn(Optional.of(product));
    when(productRepository.save(any(InventoryProduct.class))).thenAnswer(invocation -> invocation.getArgument(0));

    InventoryProduct returned = inventoryService.processReturn(2, 1, true, "Broken on arrival", 11, 1);

    assertEquals(2, returned.getInStock());
    verify(movementRepository).save(argThat(movement -> movement.getMovementType().equals("DAMAGE")
        && movement.getQuantity() == 1 && movement.getQuantityBefore() == 2
        && movement.getQuantityAfter() == 2 && movement.getDamagedQuantityBefore() == 0
        && movement.getDamagedQuantityAfter() == 1 && movement.getNotes().contains("damaged")));
    verify(damagedItemRepository).save(argThat(item -> item.getQuantity() == 1
        && item.getRemainingQuantity() == 1 && item.getSkuSnapshot().equals("TEST-SKU")));
  }

  private InventoryProduct product(int quantity) {
    InventoryProduct product = new InventoryProduct();
    product.setId(2);
    product.setName("Test product");
    product.setSku("TEST-SKU");
    product.setInStock(quantity);
    return product;
  }
}
