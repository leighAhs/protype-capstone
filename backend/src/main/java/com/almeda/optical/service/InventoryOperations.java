package com.almeda.optical.service;

import com.almeda.optical.model.InventoryProduct;

public interface InventoryOperations {
  InventoryProduct deductForSale(Integer productId, Integer quantity, String notes,
                                 Integer transactionItemId, Integer userId);

  InventoryProduct restoreCancelledSale(Integer productId, Integer quantity, String notes,
                                        Integer transactionItemId, Integer userId);

  InventoryProduct processReturn(Integer productId, Integer quantity, boolean damaged,
                                 String notes, Integer transactionItemId, Integer userId);
}
