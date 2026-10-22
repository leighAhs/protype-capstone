package com.almeda.optical.service;

import com.almeda.optical.model.InventoryProduct;
import com.almeda.optical.model.Transaction;
import com.almeda.optical.model.TransactionItem;
import com.almeda.optical.repository.InventoryProductRepository;
import com.almeda.optical.repository.InventoryDamagedItemRepository;
import com.almeda.optical.repository.TransactionItemRepository;
import com.almeda.optical.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Service
public class ForecastService {
  private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy");
  private final TransactionRepository transactionRepository;
  private final TransactionItemRepository transactionItemRepository;
  private final InventoryProductRepository inventoryProductRepository;
  private final InventoryDamagedItemRepository damagedItemRepository;

  public ForecastService(TransactionRepository transactionRepository,
                         TransactionItemRepository transactionItemRepository,
                         InventoryProductRepository inventoryProductRepository,
                         InventoryDamagedItemRepository damagedItemRepository) {
    this.transactionRepository = transactionRepository;
    this.transactionItemRepository = transactionItemRepository;
    this.inventoryProductRepository = inventoryProductRepository;
    this.damagedItemRepository = damagedItemRepository;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> demandForecast() {
    LocalDate today = LocalDate.now();
    YearMonth currentMonth = YearMonth.from(today);
    YearMonth completedThrough = currentMonth.minusMonths(1);
    YearMonth firstForecastMonth = currentMonth.plusMonths(1);
    List<Transaction> transactions = transactionRepository.findAll();
    Map<String, Transaction> transactionById = new HashMap<>();
    for (Transaction transaction : transactions) transactionById.put(transaction.getTxnId(), transaction);

    Map<Integer, TreeMap<YearMonth, Double>> history = new HashMap<>();
    Map<YearMonth, MonthlyTotals> totals = new TreeMap<>();
    Map<Integer, Map<YearMonth, MonthlyTotals>> productTotals = new HashMap<>();
    for (TransactionItem item : transactionItemRepository.findAll()) {
      Transaction transaction = transactionById.get(item.getTxnId());
      if (transaction == null || !isSale(transaction) || item.getInventoryProductId() == null) continue;
      YearMonth month = parseMonth(transaction.getTxDate());
      if (month == null || month.isAfter(currentMonth)) continue;
      double quantity = item.getQuantity() == null ? 0 : item.getQuantity();
      double units = Math.max(0, quantity - item.getQuantityReturned());
      double revenue = quantity == 0 ? 0.0 : Math.max(0.0, item.getLineTotal() * units / quantity);
      history.computeIfAbsent(item.getInventoryProductId(), ignored -> new TreeMap<>())
          .merge(month, units, Double::sum);
      productTotals.computeIfAbsent(item.getInventoryProductId(), ignored -> new TreeMap<>())
          .computeIfAbsent(month, ignored -> new MonthlyTotals()).add(units, revenue);
      totals.computeIfAbsent(month, ignored -> new MonthlyTotals()).add(units, revenue);
    }

    List<InventoryProduct> products = inventoryProductRepository.findAll();
    Map<Integer, InventoryProduct> productById = new HashMap<>();
    for (InventoryProduct product : products) productById.put(product.getId(), product);

    List<Map<String, Object>> productActuals = new ArrayList<>();
    productTotals.forEach((productId, monthlyTotals) -> {
      InventoryProduct product = productById.get(productId);
      if (product == null) return;
      monthlyTotals.forEach((month, value) -> {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("productId", productId);
        row.put("productName", product.getName());
        row.put("sku", product.getSku());
        row.put("period", month.toString());
        row.put("units", roundUnits(value.units));
        row.put("revenue", value.revenue);
        productActuals.add(row);
      });
    });
    productActuals.sort(Comparator.comparing((Map<String, Object> row) -> row.get("productName").toString())
        .thenComparing(row -> row.get("period").toString()));

    List<Map<String, Object>> actuals = new ArrayList<>();
    totals.forEach((month, value) -> actuals.add(Map.of(
        "period", month.toString(), "units", value.units, "revenue", value.revenue)));

    List<Map<String, Object>> forecasts = new ArrayList<>();
    for (Map.Entry<Integer, TreeMap<YearMonth, Double>> entry : history.entrySet()) {
      InventoryProduct product = productById.get(entry.getKey());
      if (product == null) continue;
      TreeMap<YearMonth, Double> series = completeHistory(entry.getValue(), completedThrough);
      int monthsOfHistory = entry.getValue().headMap(completedThrough, true).size();
      for (int offset = 0; offset < 6; offset++) {
        YearMonth period = firstForecastMonth.plusMonths(offset);
        ForecastPoint point = forecast(series, period, completedThrough);
        String confidence = monthsOfHistory >= 24 && point.hasSeasonalHistory() ? "Medium"
            : monthsOfHistory >= 12 && point.hasSeasonalHistory() ? "Medium" : "Low";
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("productId", product.getId());
        row.put("productName", product.getName());
        row.put("sku", product.getSku());
        row.put("period", period.toString());
        row.put("units", roundUnits(point.units()));
        row.put("confidence", confidence);
        row.put("method", point.hasSeasonalHistory()
            ? "50% prior-year same month + 50% recent 3-month average"
            : "Recent 3-month average; insufficient seasonal history");
        forecasts.add(row);
      }
    }
    forecasts.sort(Comparator.comparing((Map<String, Object> row) -> row.get("productName").toString())
        .thenComparing(row -> row.get("period").toString()));

    return Map.of(
        "actuals", actuals,
        "productActuals", productActuals,
        "forecasts", forecasts,
        "backtest", backtest(history, currentMonth),
        "limitations", "Only structured, stock-linked transaction lines are used. Legacy free-text sales are excluded. "
            + "No inbound purchase orders or lead-time data are available.");
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> monthlyRows() {
    Map<String, Object> demand = demandForecast();
    List<Map<String, Object>> rows = new ArrayList<>();
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> actuals = (List<Map<String, Object>>) demand.get("actuals");
    for (Map<String, Object> actual : actuals) {
      YearMonth period = YearMonth.parse(actual.get("period").toString());
      rows.add(Map.of("month", period.format(MONTH_LABEL), "period", period.toString(),
          "type", "Actual", "revenue", actual.get("revenue"), "units", actual.get("units"),
          "confidence", "Observed"));
    }
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> forecast = (List<Map<String, Object>>) demand.get("forecasts");
    Map<String, Double> aggregate = new TreeMap<>();
    for (Map<String, Object> row : forecast) {
      aggregate.merge(row.get("period").toString(), ((Number) row.get("units")).doubleValue(), Double::sum);
    }
    aggregate.forEach((period, units) -> {
      YearMonth month = YearMonth.parse(period);
      rows.add(Map.of("month", month.format(MONTH_LABEL), "period", period,
          "type", "Forecast", "revenue", 0, "units", roundUnits(units), "confidence", "Low / Medium"));
    });
    return rows;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> topDemand() {
    Map<String, Double> unitsByProduct = new HashMap<>();
    Map<String, Transaction> transactions = new HashMap<>();
    transactionRepository.findAll().forEach(tx -> transactions.put(tx.getTxnId(), tx));
    LocalDate cutoff = LocalDate.now().minusDays(90);
    for (TransactionItem item : transactionItemRepository.findAll()) {
      Transaction transaction = transactions.get(item.getTxnId());
      if (transaction == null || !isSale(transaction) || item.getInventoryProductId() == null) continue;
      LocalDate date = parseDate(transaction.getTxDate());
      if (date == null || date.isBefore(cutoff) || date.isAfter(LocalDate.now())) continue;
      unitsByProduct.merge(String.valueOf(item.getInventoryProductId()),
          (double) Math.max(0, item.getQuantity() - item.getQuantityReturned()), Double::sum);
    }
    List<Map<String, Object>> forecastRows = castRows(demandForecast().get("forecasts"));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (InventoryProduct product : inventoryProductRepository.findAll()) {
      double sold = unitsByProduct.getOrDefault(String.valueOf(product.getId()), 0.0);
      if (sold <= 0) continue;
      double suggested = 0;
      double nextQuarterDemand = forecastRows.stream()
          .filter(row -> product.getId().equals(row.get("productId")))
          .limit(3)
          .mapToDouble(row -> ((Number) row.get("units")).doubleValue())
          .sum();
      long quarantined = damagedItemRepository.sumStockCountedRemainingByProductId(product.getId());
      long sellable = Math.max(0L, product.getInStock().longValue() - quarantined);
      suggested = Math.max(0, Math.ceil(nextQuarterDemand - sellable));
      rows.add(Map.of("product", product.getName(), "units", (int) sold, "restock", (int) suggested,
          "coverage", "Forecast demand minus sellable stock; no reorder threshold applied"));
    }
    rows.sort(Comparator.comparingInt((Map<String, Object> row) -> (int) row.get("units")).reversed());
    return rows.stream().limit(10).toList();
  }

  private List<Map<String, Object>> castRows(Object value) {
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> rows = (List<Map<String, Object>>) value;
    return rows;
  }

  private Map<String, Object> backtest(Map<Integer, TreeMap<YearMonth, Double>> history, YearMonth currentMonth) {
    int samples = 0;
    double absolutePercentageError = 0;
    YearMonth latestMonth = currentMonth.minusMonths(1);
    for (TreeMap<YearMonth, Double> series : history.values()) {
      for (int offset = 0; offset < 3; offset++) {
        YearMonth actualPeriod = latestMonth.minusMonths(offset);
        double actual = series.getOrDefault(actualPeriod, 0.0);
        if (actual <= 0) continue;
        TreeMap<YearMonth, Double> training = new TreeMap<>(series.headMap(actualPeriod, false));
        if (training.isEmpty()) continue;
        double predicted = forecast(training, actualPeriod, actualPeriod.minusMonths(1)).units();
        absolutePercentageError += Math.abs(actual - predicted) / actual;
        samples++;
      }
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("sampleCount", samples);
    result.put("mape", samples >= 3 ? Math.round(absolutePercentageError * 100.0 / samples * 100.0) / 100.0 : null);
    result.put("status", samples >= 3 ? "Measured on latest three nonzero product-month observations" : "Insufficient data for a stable accuracy estimate");
    return result;
  }

  private static TreeMap<YearMonth, Double> completeHistory(TreeMap<YearMonth, Double> source, YearMonth current) {
    TreeMap<YearMonth, Double> complete = new TreeMap<>(source);
    if (source.isEmpty()) return complete;
    YearMonth month = source.firstKey();
    while (!month.isAfter(current)) {
      complete.putIfAbsent(month, 0.0);
      month = month.plusMonths(1);
    }
    return complete;
  }

  private static ForecastPoint forecast(TreeMap<YearMonth, Double> history, YearMonth target,
                                        YearMonth lastCompletedMonth) {
    double recent = 0;
    int months = 0;
    for (int offset = 0; offset < 3; offset++) {
      YearMonth period = lastCompletedMonth.minusMonths(offset);
      if (history.containsKey(period)) {
        recent += history.get(period);
        months++;
      }
    }
    double recentAverage = months == 0 ? 0 : recent / months;
    Double seasonal = history.get(target.minusYears(1));
    if (seasonal == null) return new ForecastPoint(recentAverage, false);
    return new ForecastPoint(Math.max(0, 0.5 * seasonal + 0.5 * recentAverage), true);
  }

  private static boolean isSale(Transaction transaction) {
    String status = transaction.getItemStatus();
    return !"Cancelled".equalsIgnoreCase(status) && !"Voided".equalsIgnoreCase(status);
  }

  private static YearMonth parseMonth(String date) {
    LocalDate parsed = parseDate(date);
    return parsed == null ? null : YearMonth.from(parsed);
  }

  private static LocalDate parseDate(String date) {
    try {
      return date == null ? null : LocalDate.parse(date);
    } catch (DateTimeParseException exception) {
      return null;
    }
  }

  private static double roundUnits(double units) {
    return Math.round(units * 100.0) / 100.0;
  }

  private record ForecastPoint(double units, boolean hasSeasonalHistory) {}

  private static final class MonthlyTotals {
    double units;
    double revenue;
    void add(double addedUnits, double addedRevenue) {
      units += addedUnits;
      revenue += addedRevenue;
    }
  }
}
