import test from 'node:test';
import assert from 'node:assert/strict';
import {
  CLIENT_ANNUAL_SALES_ESTIMATE,
  CLIENT_MONTHLY_SALES_ESTIMATE,
  buildClientSalesForecast
} from './clientSalesForecastModel.js';

test('projects the next 12 months and reconciles the seasonal curve to the annual estimate', () => {
  const result = buildClientSalesForecast(new Date(2026, 9, 21));

  assert.equal(result.forecast.length, 12);
  assert.equal(result.forecast[0].period, '2026-11');
  assert.equal(result.forecast[2].period, '2027-01');
  assert.ok(Math.abs(result.forecast.reduce((total, month) => total + month.revenue, 0)
    - CLIENT_ANNUAL_SALES_ESTIMATE) < 0.01);
  assert.deepEqual(result.forecast.map((month) => month.season), [
    'gradual', 'gradual', 'high', 'high', 'low', 'low',
    'low', 'high', 'high', 'low', 'low', 'low'
  ]);
  assert.ok(result.forecast.find((month) => month.period === '2027-01').revenue > result.monthlyAverage);
  assert.ok(result.forecast.find((month) => month.period === '2027-03').revenue < result.monthlyAverage);
});

test('allocates annual and monthly sales across the client-provided product mix', () => {
  const result = buildClientSalesForecast(new Date(2026, 9, 21));
  const shares = result.categories.reduce((total, category) => total + category.share, 0);
  const annualCategoryRevenue = result.categories.reduce((total, category) => total + category.annualRevenue, 0);

  assert.equal(shares, 1);
  assert.equal(annualCategoryRevenue, CLIENT_ANNUAL_SALES_ESTIMATE);
  assert.equal(result.categories[0].annualRevenue, 6_000_000);
  assert.equal(result.categories[0].monthlyAverageRevenue, 500_000);
  assert.ok(result.forecast.every((month) => Math.abs(
    month.categoryRevenue.reduce((total, category) => total + category.revenue, 0) - month.revenue
  ) < 0.01));
  assert.equal(CLIENT_MONTHLY_SALES_ESTIMATE * 12, 18_000_000);
});

test('gives seasonal stock guidance without inventing reorder quantities', () => {
  const result = buildClientSalesForecast(new Date(2026, 9, 21));

  assert.match(result.forecast.find((month) => month.period === '2027-01').stockGuidance, /Prepare ahead/);
  assert.match(result.forecast.find((month) => month.period === '2027-03').stockGuidance, /avoid blanket restocking/);
  assert.match(result.forecast.find((month) => month.period === '2026-12').stockGuidance, /monitor stock/);
});
