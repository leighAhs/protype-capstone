package com.almeda.optical.service;

import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionItem;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.InventoryDamagedItemRepository;
import com.almeda.optical.repository.TransactionItemRepository;
import com.almeda.optical.repository.TransactionRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ForecastServiceTest {
  @Test
  void derivesLowConfidenceProductDemandFromStructuredSalesLines() {
    TransactionRepository transactions = mock(TransactionRepository.class);
    TransactionItemRepository items = mock(TransactionItemRepository.class);
    InventoryProductRepository products = mock(InventoryProductRepository.class);
    InventoryDamagedItemRepository damagedItems = mock(InventoryDamagedItemRepository.class);
    YearMonth previousMonth = YearMonth.now().minusMonths(1);

    Transaction transaction = new Transaction();
    transaction.setTxnId("TXN-forecast");
    transaction.setTxDate(previousMonth.atDay(15).toString());
    transaction.setItemStatus("Processing");
    Transaction cancelled = new Transaction();
    cancelled.setTxnId("TXN-cancelled");
    cancelled.setTxDate(previousMonth.atDay(16).toString());
    cancelled.setItemStatus("Cancelled");
    Transaction voided = new Transaction();
    voided.setTxnId("TXN-voided");
    voided.setTxDate(previousMonth.atDay(17).toString());
    voided.setItemStatus("Voided");
    TransactionItem line = new TransactionItem();
    line.setTxnId(transaction.getTxnId());
    line.setQuantity(3);
    line.setQuantityReturned(1);
    line.setUnitPrice(25.0);
    line.setLineTotal(75.0);
    line.setInventoryProductId(5);
    TransactionItem cancelledLine = new TransactionItem();
    cancelledLine.setTxnId(cancelled.getTxnId());
    cancelledLine.setQuantity(10);
    cancelledLine.setUnitPrice(25.0);
    cancelledLine.setLineTotal(250.0);
    cancelledLine.setInventoryProductId(5);
    TransactionItem voidedLine = new TransactionItem();
    voidedLine.setTxnId(voided.getTxnId());
    voidedLine.setQuantity(20);
    voidedLine.setUnitPrice(25.0);
    voidedLine.setLineTotal(500.0);
    voidedLine.setInventoryProductId(5);
    InventoryProduct product = new InventoryProduct();
    product.setId(5);
    product.setName("History-limited Frame");
    product.setSku("HIST-5");
    product.setInStock(5);
    when(transactions.findAll()).thenReturn(List.of(transaction, cancelled, voided));
    when(items.findAll()).thenReturn(List.of(line, cancelledLine, voidedLine));
    when(products.findAll()).thenReturn(List.of(product));
    when(damagedItems.sumStockCountedRemainingByProductId(5)).thenReturn(2L);

    ForecastService forecastService = new ForecastService(transactions, items, products, damagedItems);
    Map<String, Object> result = forecastService.demandForecast();

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> forecast = (List<Map<String, Object>>) result.get("forecasts");
    assertEquals(6, forecast.size());
    assertEquals(YearMonth.now().plusMonths(1).toString(), forecast.get(0).get("period"));
    assertEquals(2.0, forecast.get(0).get("units"));
    assertEquals("Low", forecast.get(0).get("confidence"));
    assertTrue(forecast.get(0).get("method").toString().contains("insufficient seasonal history"));
    assertTrue(result.get("limitations").toString().contains("Legacy free-text sales are excluded"));

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> productActuals = (List<Map<String, Object>>) result.get("productActuals");
    assertEquals(1, productActuals.size());
    assertEquals("History-limited Frame", productActuals.get(0).get("productName"));
    assertEquals(2.0, productActuals.get(0).get("units"));
    assertEquals(50.0, productActuals.get(0).get("revenue"));

    @SuppressWarnings("unchecked")
    Map<String, Object> backtest = (Map<String, Object>) result.get("backtest");
    assertNull(backtest.get("mape"));

    assertEquals(3, forecastService.topDemand().get(0).get("restock"));
  }

}
