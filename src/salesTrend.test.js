import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildSalesTrendData,
  getSalesChartState,
  getSelectedProductIds,
  toggleSelectedProduct
} from './salesTrend.js';

const actuals = [
  { productId: 1, productName: 'Indigo frame', period: '2025-01', units: 2 },
  { productId: 1, productName: 'Indigo frame', period: '2025-02', units: 3 },
  { productId: 2, productName: 'Coral frame', period: '2025-01', units: 8 },
  { productId: 2, productName: 'Coral frame', period: '2025-04', units: 1 }
];

test('maps product actuals and forecasts into separate chronological monthly series', () => {
  const result = buildSalesTrendData(actuals, [
    { productId: 1, productName: 'Indigo frame', period: '2025-05', units: 4 }
  ], { range: 'all', grouping: 'month', now: new Date(2025, 4, 1) });

  assert.deepEqual(result.products.map((product) => product.name), ['Coral frame', 'Indigo frame']);
  assert.deepEqual(result.periods.map((period) => period.key), ['2025-01', '2025-02', '2025-03', '2025-04', '2025-05']);
  assert.deepEqual(result.periods.map((period) => period.series[0]), [
    { productId: '2', actual: 8, forecast: null },
    { productId: '2', actual: 0, forecast: null },
    { productId: '2', actual: 0, forecast: null },
    { productId: '2', actual: 1, forecast: null },
    { productId: '2', actual: null, forecast: null }
  ]);
  assert.equal(result.periods[4].series[1].forecast, 4);
});

test('groups values by quarter and year without combining actuals with forecasts', () => {
  const rows = [
    ...actuals,
    { productId: 1, productName: 'Indigo frame', period: '2025-05', units: 4 }
  ];
  const quarterly = buildSalesTrendData(rows.slice(0, 4), rows.slice(4), {
    range: 'all', grouping: 'quarter', now: new Date(2025, 4, 1)
  });
  assert.deepEqual(quarterly.periods.map((period) => period.label), ['Q1 2025', 'Q2 2025']);
  assert.equal(quarterly.periods[0].series[1].actual, 5);
  assert.equal(quarterly.periods[1].series[1].forecast, 4);

  const yearly = buildSalesTrendData(rows.slice(0, 4), rows.slice(4), {
    range: 'all', grouping: 'year', now: new Date(2025, 4, 1)
  });
  assert.equal(yearly.periods[0].series[1].actual, 5);
  assert.equal(yearly.periods[0].series[1].forecast, 4);
});

test('keeps a zero forecast as a real plotted value', () => {
  const result = buildSalesTrendData(actuals, [
    { productId: 1, productName: 'Indigo frame', period: '2025-05', units: 0 }
  ], { range: 'all', grouping: 'month', now: new Date(2025, 4, 1) });

  assert.equal(result.periods[4].series[1].forecast, 0);
});

test('applies a rolling time range and keeps the product list selectable', () => {
  const result = buildSalesTrendData([
    { productId: 1, productName: 'Old', period: '2023-01', units: 100 },
    { productId: 2, productName: 'Recent', period: '2025-04', units: 2 },
    { productId: 2, productName: 'Recent', period: '2025-05', units: 3 }
  ], [], { range: '2', grouping: 'month', now: new Date(2025, 4, 1) });

  assert.deepEqual(result.products.map((product) => product.id), ['2']);
  assert.deepEqual(result.periods.map((period) => period.key), ['2025-04', '2025-05']);
});

test('defaults to four products and supports selecting and toggling product lines', () => {
  const products = ['a', 'b', 'c', 'd', 'e'].map((id) => ({ id }));
  const defaults = getSelectedProductIds(products, null);
  assert.deepEqual(defaults, ['a', 'b', 'c', 'd']);
  assert.deepEqual(toggleSelectedProduct(null, defaults, 'b'), ['a', 'c', 'd']);
  assert.deepEqual(toggleSelectedProduct(['a', 'c'], defaults, 'e'), ['a', 'c', 'e']);
  assert.deepEqual(getSelectedProductIds(products, ['e', 'unknown']), ['e']);
});

test('reports visible loading, API error, empty-data, and no-selection states', () => {
  assert.equal(getSalesChartState({ status: 'loading', hasProducts: false, selectedCount: 0 }), 'loading');
  assert.equal(getSalesChartState({ status: 'error', error: 'Network unavailable', hasProducts: false, selectedCount: 0 }), 'error');
  assert.equal(getSalesChartState({ status: 'ready', hasProducts: false, selectedCount: 0 }), 'no-data');
  assert.equal(getSalesChartState({ status: 'ready', hasProducts: true, selectedCount: 0 }), 'no-selection');
});
