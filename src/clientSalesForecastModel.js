export const CLIENT_ANNUAL_SALES_ESTIMATE = 15_000_000;
export const CLIENT_MONTHLY_SALES_ESTIMATE = 1_500_000;

export const CLIENT_SALES_CATEGORIES = [
  { name: 'Lenses', share: 0.4 },
  { name: 'Prescriptions', share: 0.3 },
  { name: 'Contact lenses', share: 0.15 },
  { name: 'Sunglasses', share: 0.1 },
  { name: 'Other products (accessories)', share: 0.05 }
];

const HIGH_MONTHS = new Set([0, 1, 5, 6]);
const LOW_MONTHS = new Set([2, 3, 4, 7, 8, 9]);
const SEASONAL_WEIGHTS = { high: 1.15, low: 0.85, gradual: 1 };
export const CLIENT_SALES_FORECAST_MONTHS = 12;

function getSeason(month) {
  if (HIGH_MONTHS.has(month)) return 'high';
  if (LOW_MONTHS.has(month)) return 'low';
  return 'gradual';
}

function getStockGuidance(season) {
  if (season === 'high') {
    return 'Prepare ahead: check product stock and place needed orders before the peak.';
  }
  if (season === 'low') {
    return 'Lower-demand period: avoid blanket restocking; follow product-level stock alerts.';
  }
  return 'Gradual rise: monitor stock and maintain normal replenishment.';
}

export function buildClientSalesForecast(now = new Date()) {
  const months = Array.from({ length: CLIENT_SALES_FORECAST_MONTHS }, (_, index) => {
    const date = new Date(now.getFullYear(), now.getMonth() + index + 1, 1);
    const season = getSeason(date.getMonth());
    return { date, season, weight: SEASONAL_WEIGHTS[season] };
  });
  const weightTotal = months.reduce((total, month) => total + month.weight, 0);

  const forecast = months.map(({ date, season, weight }) => {
    const revenue = CLIENT_ANNUAL_SALES_ESTIMATE * weight / weightTotal;
    return {
      period: `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`,
      month: new Intl.DateTimeFormat('en', { month: 'long', year: 'numeric' }).format(date),
      season,
      revenue,
      varianceFromAverage: (weight / (weightTotal / CLIENT_SALES_FORECAST_MONTHS) - 1) * 100,
      categoryRevenue: CLIENT_SALES_CATEGORIES.map((category) => ({
        name: category.name,
        share: category.share,
        revenue: revenue * category.share
      })),
      stockGuidance: getStockGuidance(season)
    };
  });

  return {
    annualRevenue: CLIENT_ANNUAL_SALES_ESTIMATE,
    monthlyAverage: CLIENT_ANNUAL_SALES_ESTIMATE / CLIENT_SALES_FORECAST_MONTHS,
    forecast,
    categories: CLIENT_SALES_CATEGORIES.map((category) => ({
      ...category,
      annualRevenue: CLIENT_ANNUAL_SALES_ESTIMATE * category.share,
      monthlyAverageRevenue: CLIENT_ANNUAL_SALES_ESTIMATE * category.share / CLIENT_SALES_FORECAST_MONTHS
    }))
  };
}
