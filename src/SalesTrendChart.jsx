import React, { useMemo, useState } from 'react';
import { buildSalesTrendData, getSalesChartState, getSelectedProductIds, toggleSelectedProduct } from './salesTrend';

const COLORS = ['#4f46e5', '#d94f45', '#087f9c', '#a96500', '#7c3aed', '#087a68'];
const MARKERS = ['circle', 'square', 'diamond', 'triangle'];
const CHART = { width: 920, height: 390, left: 76, right: 24, top: 24, bottom: 66 };
const numberFormat = new Intl.NumberFormat('en', { maximumFractionDigits: 2 });

function Marker({ shape, x, y, color, size = 5 }) {
  const shared = { fill: '#fff', stroke: color, strokeWidth: 2.5 };
  if (shape === 'square') return <rect x={x - size} y={y - size} width={size * 2} height={size * 2} rx="1" {...shared} />;
  if (shape === 'diamond') return <polygon points={`${x},${y - size - 1} ${x + size + 1},${y} ${x},${y + size + 1} ${x - size - 1},${y}`} {...shared} />;
  if (shape === 'triangle') return <polygon points={`${x},${y - size - 1} ${x + size + 1},${y + size} ${x - size - 1},${y + size}`} {...shared} />;
  return <circle cx={x} cy={y} r={size} {...shared} />;
}

function getPath(points, valueName, xFor, yFor) {
  return points.map((point, index) => {
    const value = point[valueName];
    if (value === null) return '';
    return `${index === 0 || points[index - 1][valueName] === null ? 'M' : 'L'}${xFor(index)},${yFor(value)}`;
  }).filter(Boolean).join(' ');
}

export default function SalesTrendChart({ status, error, productActuals, forecasts }) {
  const [range, setRange] = useState('12');
  const [grouping, setGrouping] = useState('month');
  const [selectedProductIds, setSelectedProductIds] = useState(null);
  const [focusedPoint, setFocusedPoint] = useState(null);
  const data = useMemo(() => buildSalesTrendData(productActuals, forecasts, { range, grouping }), [
    productActuals, forecasts, range, grouping
  ]);
  const defaultSelection = data.products.slice(0, 4).map((product) => product.id);
  const selection = getSelectedProductIds(data.products, selectedProductIds);
  const chartState = getSalesChartState({
    status,
    error,
    hasProducts: data.products.length > 0,
    selectedCount: selection.length
  });
  const selectedProducts = data.products.filter((product) => selection.includes(product.id));
  const selectedSeries = selectedProducts.map((product) => ({
    ...product,
    color: COLORS[data.products.findIndex((item) => item.id === product.id) % COLORS.length],
    marker: MARKERS[data.products.findIndex((item) => item.id === product.id) % MARKERS.length]
  }));
  const visibleValues = data.periods.flatMap((period) => period.series
    .filter((point) => selection.includes(point.productId))
    .flatMap((point) => [point.actual, point.forecast])
    .filter((value) => value !== null));
  const maxValue = Math.max(1, ...visibleValues);
  const yStep = Math.max(1, Math.ceil(maxValue / 4));
  const plotWidth = CHART.width - CHART.left - CHART.right;
  const plotHeight = CHART.height - CHART.top - CHART.bottom;
  const xFor = (index) => CHART.left + (data.periods.length < 2 ? plotWidth / 2 : index * plotWidth / (data.periods.length - 1));
  const yFor = (value) => CHART.top + plotHeight - (value / (yStep * 4)) * plotHeight;
  const labelStride = Math.max(1, Math.ceil(data.periods.length / 8));
  const actualPeriodCount = data.periods.filter((period) => period.series.some((point) => point.actual !== null)).length;
  const periodUnit = grouping === 'month' ? 'monthly period' : grouping;
  const hasVisibleForecast = data.periods.some((period) => period.series.some((point) => selection.includes(point.productId) && point.forecast !== null));
  const toggleProduct = (productId) => {
    setSelectedProductIds(toggleSelectedProduct(selectedProductIds, defaultSelection, productId));
    setFocusedPoint(null);
  };
  return (
    <section className="card sales-trend-card" aria-labelledby="sales-trend-title">
      <div className="sales-trend-heading">
        <div>
          <div className="card-title" id="sales-trend-title">Product sales trends</div>
          <p className="sales-trend-subtitle">Net units sold from structured sales lines · forecasts are shown only when available</p>
        </div>
        <div className="sales-trend-controls">
          <label className="sales-trend-control">
            <span>History</span>
            <select value={range} onChange={(event) => setRange(event.target.value)}>
              <option value="12">Past 12 months</option>
              <option value="24">Past 24 months</option>
              <option value="all">All history</option>
            </select>
          </label>
          <label className="sales-trend-control">
            <span>Group by</span>
            <select value={grouping} onChange={(event) => setGrouping(event.target.value)}>
              <option value="month">Month</option>
              <option value="quarter">Quarter</option>
              <option value="year">Year</option>
            </select>
          </label>
        </div>
      </div>

      {chartState === 'loading' ? (
        <div className="sales-trend-message" role="status">Loading sales history…</div>
      ) : null}
      {chartState === 'error' ? (
        <div className="sales-trend-message sales-trend-error" role="alert">Sales history could not be loaded: {error}</div>
      ) : null}
      {chartState === 'no-data' ? (
        <div className="sales-trend-message" role="status">No structured product sales history is available for this time range. The chart will appear when product-linked sales are recorded.</div>
      ) : null}
      {chartState === 'no-selection' ? (
        <div className="sales-trend-message" role="status">Select at least one product to display its sales trend.</div>
      ) : null}

      {data.products.length > 0 && chartState !== 'loading' && chartState !== 'error' ? (
        <>
          <div className="sales-trend-selection">
            <div className="sales-trend-selection-label">
              Compare products <span>{selection.length} selected</span>
              {selectedProductIds === null ? <small> · Top four by units sold selected</small> : null}
            </div>
            <div className="sales-trend-product-options">
              {data.products.map((product) => {
                const index = data.products.indexOf(product);
                return (
                  <label className="sales-trend-product-option" key={product.id}>
                    <input
                      type="checkbox"
                      checked={selection.includes(product.id)}
                      onChange={() => toggleProduct(product.id)}
                    />
                    <span className="sales-trend-product-swatch" style={{ '--series-color': COLORS[index % COLORS.length] }} />
                    <span>{product.name}</span>
                  </label>
                );
              })}
            </div>
          </div>
          {chartState === 'ready' ? (
            <>
              {actualPeriodCount < 2 ? (
                <p className="sales-trend-limitation" role="note">
                  Only {actualPeriodCount} historical {periodUnit}{actualPeriodCount === 1 ? '' : 's'} {actualPeriodCount === 1 ? 'is' : 'are'} available; a reliable trend cannot yet be established at this grouping.
                </p>
              ) : null}
              <div className="sales-trend-tooltip" aria-live="polite" aria-atomic="true">
                {focusedPoint
                  ? <><strong>{focusedPoint.period}</strong><span>{focusedPoint.product}</span><span>{numberFormat.format(focusedPoint.value)} units · {focusedPoint.type}</span></>
                  : <span>Hover over a point or focus it with the keyboard to inspect exact values.</span>}
              </div>
              <div className="sales-trend-chart-scroll">
                <svg
                  className="sales-trend-svg"
                  viewBox={`0 0 ${CHART.width} ${CHART.height}`}
                  role="group"
                  aria-label="Product sales line chart showing net units sold by period"
                >
                  {[0, 1, 2, 3, 4].map((tick) => {
                    const value = yStep * (4 - tick);
                    const y = CHART.top + tick * plotHeight / 4;
                    return (
                      <g key={tick}>
                        <line x1={CHART.left} x2={CHART.width - CHART.right} y1={y} y2={y} className="sales-trend-gridline" />
                        <text x={CHART.left - 12} y={y + 4} textAnchor="end" className="sales-trend-axis-label">{numberFormat.format(value)}</text>
                      </g>
                    );
                  })}
                  {data.periods.map((period, index) => index % labelStride === 0 || index === data.periods.length - 1 ? (
                    <text key={period.key} x={xFor(index)} y={CHART.height - 38} textAnchor="middle" className="sales-trend-axis-label">
                      {period.label}
                    </text>
                  ) : null)}
                  <text x={CHART.left + plotWidth / 2} y={CHART.height - 8} textAnchor="middle" className="sales-trend-axis-title">Period</text>
                  <text
                    x="17"
                    y={CHART.top + plotHeight / 2}
                    textAnchor="middle"
                    transform={`rotate(-90 17 ${CHART.top + plotHeight / 2})`}
                    className="sales-trend-axis-title"
                  >
                    Units sold
                  </text>
                  {selectedSeries.map((product) => {
                    const productIndex = data.products.findIndex((item) => item.id === product.id);
                    const points = data.periods.map((period) => period.series.find((point) => point.productId === product.id));
                    const stageXFor = (index, stage) => {
                      const point = points[index];
                      const offset = point.actual !== null && point.forecast !== null
                        ? (stage === 'actual' ? -4 : 4)
                        : 0;
                      return xFor(index) + offset;
                    };
                    const actualPath = getPath(points, 'actual', (index) => stageXFor(index, 'actual'), yFor);
                    const forecastPath = getPath(points, 'forecast', (index) => stageXFor(index, 'forecast'), yFor);
                    return (
                      <g key={product.id}>
                        {actualPath ? <path d={actualPath} fill="none" stroke={product.color} strokeWidth="2.8" strokeLinecap="round" strokeLinejoin="round" /> : null}
                        {forecastPath ? <path d={forecastPath} fill="none" stroke={product.color} strokeWidth="2.8" strokeDasharray="7 5" strokeLinecap="round" strokeLinejoin="round" /> : null}
                        {points.map((point, index) => point && point.actual !== null ? (
                          <g
                            key={`${product.id}-${data.periods[index].key}-actual`}
                            className="sales-trend-marker"
                            role="button"
                            tabIndex="0"
                            aria-label={`${data.periods[index].label}, ${product.name}, ${numberFormat.format(point.actual)} units sold, actual`}
                            onMouseEnter={() => setFocusedPoint({ period: data.periods[index].label, product: product.name, value: point.actual, type: 'actual' })}
                            onMouseLeave={() => setFocusedPoint(null)}
                            onFocus={() => setFocusedPoint({ period: data.periods[index].label, product: product.name, value: point.actual, type: 'actual' })}
                            onBlur={() => setFocusedPoint(null)}
                          >
                            <circle cx={stageXFor(index, 'actual')} cy={yFor(point.actual)} r="11" fill="transparent" />
                            <Marker shape={MARKERS[productIndex % MARKERS.length]} x={stageXFor(index, 'actual')} y={yFor(point.actual)} color={product.color} />
                            <title>{`${data.periods[index].label} · ${product.name}: ${numberFormat.format(point.actual)} units sold (actual)`}</title>
                          </g>
                        ) : null)}
                        {points.map((point, index) => point && point.forecast !== null ? (
                          <g
                            key={`${product.id}-${data.periods[index].key}-forecast`}
                            className="sales-trend-marker"
                            role="button"
                            tabIndex="0"
                            aria-label={`${data.periods[index].label}, ${product.name}, ${numberFormat.format(point.forecast)} units, forecast`}
                            onMouseEnter={() => setFocusedPoint({ period: data.periods[index].label, product: product.name, value: point.forecast, type: 'forecast' })}
                            onMouseLeave={() => setFocusedPoint(null)}
                            onFocus={() => setFocusedPoint({ period: data.periods[index].label, product: product.name, value: point.forecast, type: 'forecast' })}
                            onBlur={() => setFocusedPoint(null)}
                          >
                            <circle cx={stageXFor(index, 'forecast')} cy={yFor(point.forecast)} r="11" fill="transparent" />
                            <Marker shape={MARKERS[productIndex % MARKERS.length]} x={stageXFor(index, 'forecast')} y={yFor(point.forecast)} color={product.color} />
                            <title>{`${data.periods[index].label} · ${product.name}: ${numberFormat.format(point.forecast)} units (forecast)`}</title>
                          </g>
                        ) : null)}
                      </g>
                    );
                  })}
                </svg>
              </div>
              <div className="sales-trend-legend" aria-label="Toggle product lines">
                {selectedSeries.map((product) => (
                  <button
                    type="button"
                    key={product.id}
                    className="sales-trend-legend-item"
                    aria-pressed="true"
                    onClick={() => toggleProduct(product.id)}
                  >
                    <span className="sales-trend-legend-line" style={{ '--series-color': product.color }} />
                    <svg width="20" height="20" aria-hidden="true">
                      <Marker shape={product.marker} x={10} y={10} color={product.color} size={4} />
                    </svg>
                    <span>{product.name}</span>
                  </button>
                ))}
                <span className="sales-trend-legend-item sales-trend-stage">
                  <span className="sales-trend-legend-line" />
                  Actual
                </span>
                {hasVisibleForecast ? (
                  <span className="sales-trend-legend-item sales-trend-stage">
                    <span className="sales-trend-legend-line is-forecast" />
                    Forecast
                  </span>
                ) : null}
              </div>
            </>
          ) : null}
        </>
      ) : null}
    </section>
  );
}
