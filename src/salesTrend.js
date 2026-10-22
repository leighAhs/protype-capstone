const parseMonth = (period) => {
  const match = /^(\d{4})-(\d{2})$/.exec(String(period || ''));
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  return month >= 1 && month <= 12 ? year * 12 + month - 1 : null;
};

const monthParts = (monthIndex) => ({
  year: Math.floor(monthIndex / 12),
  month: monthIndex % 12
});

const formatMonth = (monthIndex) => {
  const { year, month } = monthParts(monthIndex);
  return new Intl.DateTimeFormat('en', { month: 'short', year: 'numeric', timeZone: 'UTC' })
    .format(new Date(Date.UTC(year, month, 1)));
};

const groupPeriod = (monthIndex, grouping) => {
  const { year, month } = monthParts(monthIndex);
  if (grouping === 'year') {
    return { key: String(year), label: String(year), order: year };
  }
  if (grouping === 'quarter') {
    const quarter = Math.floor(month / 3) + 1;
    return { key: `${year}-Q${quarter}`, label: `Q${quarter} ${year}`, order: year * 4 + quarter - 1 };
  }
  const key = `${year}-${String(month + 1).padStart(2, '0')}`;
  return { key, label: formatMonth(monthIndex), order: monthIndex };
};

const finiteUnits = (value) => {
  const units = Number(value);
  return Number.isFinite(units) && units >= 0 ? units : null;
};

export function buildSalesTrendData(productActuals = [], forecasts = [], options = {}) {
  const { range = '12', grouping = 'month', now = new Date() } = options;
  const currentMonth = now.getFullYear() * 12 + now.getMonth();
  const cutoff = range === 'all' ? Number.NEGATIVE_INFINITY : currentMonth - Number(range) + 1;
  const products = new Map();
  const actualsByProduct = new Map();
  const forecastsByProduct = new Map();
  const actualMonths = [];
  const forecastMonths = [];

  const addRows = (rows, destination, months, isForecast) => {
    rows.forEach((row) => {
      const month = parseMonth(row.period);
      const productId = row.productId ?? row.product_id;
      const units = finiteUnits(row.units);
      if (month === null || month < cutoff || productId == null || units === null) return;
      const id = String(productId);
      const productName = row.productName || row.product_name || row.name || 'Unknown product';
      if (!products.has(id)) products.set(id, { id, name: productName, sku: row.sku || '' });
      const key = `${id}:${month}`;
      destination.set(key, (destination.get(key) || 0) + units);
      months.push(month);
      if (isForecast) products.get(id).forecastUnits = (products.get(id).forecastUnits || 0) + units;
      else products.get(id).actualUnits = (products.get(id).actualUnits || 0) + units;
    });
  };

  addRows(productActuals, actualsByProduct, actualMonths, false);
  addRows(forecasts, forecastsByProduct, forecastMonths, true);

  if (!actualMonths.length) return { products: [], periods: [] };

  const observedProducts = new Map();
  productActuals.forEach((row) => {
    const month = parseMonth(row.period);
    const id = row.productId ?? row.product_id;
    const units = finiteUnits(row.units);
    if (month === null || month < cutoff || id == null || units === null) return;
    const key = String(id);
    const existing = observedProducts.get(key);
    observedProducts.set(key, {
      firstMonth: existing ? Math.min(existing.firstMonth, month) : month,
      lastMonth: existing ? Math.max(existing.lastMonth, month) : month
    });
  });

  const startMonth = Math.min(...actualMonths, ...forecastMonths);
  const endMonth = Math.max(...actualMonths, ...forecastMonths);
  const latestActualMonth = Math.max(...actualMonths);
  const groupedPeriods = new Map();
  for (let month = startMonth; month <= endMonth; month += 1) {
    const period = groupPeriod(month, grouping);
    if (!groupedPeriods.has(period.key)) groupedPeriods.set(period.key, { ...period, firstMonth: month, lastMonth: month });
    else groupedPeriods.get(period.key).lastMonth = month;
  }
  const periods = [...groupedPeriods.values()].sort((left, right) => left.order - right.order);
  const productList = [...products.values()]
    .filter((product) => observedProducts.has(product.id))
    .sort((left, right) => (right.actualUnits || 0) - (left.actualUnits || 0) || left.name.localeCompare(right.name));

  return {
    products: productList,
    periods: periods.map((period) => ({
      ...period,
      series: productList.map((product) => {
        const observed = observedProducts.get(product.id);
        let actual = null;
        let forecast = null;
        if (observed && period.lastMonth >= observed.firstMonth && period.firstMonth <= latestActualMonth) {
          actual = 0;
          for (let month = Math.max(period.firstMonth, observed.firstMonth);
            month <= Math.min(period.lastMonth, latestActualMonth); month += 1) {
            actual += actualsByProduct.get(`${product.id}:${month}`) || 0;
          }
        }
        for (let month = period.firstMonth; month <= period.lastMonth; month += 1) {
          const key = `${product.id}:${month}`;
          if (forecastsByProduct.has(key)) forecast = (forecast ?? 0) + forecastsByProduct.get(key);
        }
        return { productId: product.id, actual, forecast };
      })
    }))
  };
}

export function getSalesChartState({ status, error, hasProducts, selectedCount }) {
  if (status === 'loading') return 'loading';
  if (status === 'error' || error) return 'error';
  if (!hasProducts) return 'no-data';
  if (selectedCount === 0) return 'no-selection';
  return 'ready';
}

export function getSelectedProductIds(products, selectedIds, defaultLimit = 4) {
  if (selectedIds === null) return products.slice(0, defaultLimit).map((product) => product.id);
  return selectedIds.filter((id) => products.some((product) => product.id === id));
}

export function toggleSelectedProduct(selectedIds, defaultIds, productId) {
  const current = selectedIds === null ? defaultIds : selectedIds;
  return current.includes(productId)
    ? current.filter((id) => id !== productId)
    : [...current, productId];
}
