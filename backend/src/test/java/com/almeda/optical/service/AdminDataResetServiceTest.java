package com.almeda.optical.service;

import com.almeda.optical.model.Role;
import com.almeda.optical.model.User;
import com.almeda.optical.repository.UserActivityLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AdminDataResetServiceTest {
  private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
  private final UserActivityLogRepository activityLogRepository = mock(UserActivityLogRepository.class);
  private final AdminDataResetService service =
      new AdminDataResetService(jdbcTemplate, activityLogRepository);
  private final User superAdmin = new User(3, "owner", "hash", "Store Owner", Role.SUPER_ADMIN);

  @Test
  void customerResetRemovesCustomerHistoryAndPurchaseLinksBeforeProfiles() {
    when(jdbcTemplate.update(anyString())).thenReturn(0);
    when(jdbcTemplate.update("DELETE FROM customers")).thenReturn(6);

    assertEquals(6, service.deleteAllCustomers(superAdmin));

    var order = inOrder(jdbcTemplate, activityLogRepository);
    order.verify(jdbcTemplate).update("""
        DELETE FROM transaction_purchase_requests
        WHERE customer_id IN (SELECT id FROM customers)
        """);
    order.verify(jdbcTemplate).update("DELETE FROM customer_prescription_history");
    order.verify(jdbcTemplate).update("DELETE FROM customers");
    order.verify(activityLogRepository).save(any());
    verifyNoMoreInteractions(jdbcTemplate);
  }

  @Test
  void inventoryResetDeletesDependentWorkflowRowsBeforeProducts() {
    when(jdbcTemplate.update(anyString())).thenReturn(0);
    when(jdbcTemplate.update("DELETE FROM inventory_products")).thenReturn(8);

    assertEquals(8, service.deleteAllInventory(superAdmin));

    var order = inOrder(jdbcTemplate, activityLogRepository);
    order.verify(jdbcTemplate).update("DELETE FROM inventory_supplier_returns");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_purchase_order_returns");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_receipts");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_purchase_order_lines");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_damaged_items");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_movements");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_staff_requests");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_stock");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_purchase_orders");
    order.verify(jdbcTemplate).update("DELETE FROM inventory_products");
    order.verify(activityLogRepository).save(any());
    verifyNoMoreInteractions(jdbcTemplate);
  }
}
