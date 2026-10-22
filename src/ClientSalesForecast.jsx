import React from 'react';
import {
  CLIENT_ANNUAL_SALES_ESTIMATE,
  CLIENT_MONTHLY_SALES_ESTIMATE,
  buildClientSalesForecast
} from './clientSalesForecastModel';

const pesoFormat = new Intl.NumberFormat('en-PH', {
  style: 'currency',
  currency: 'PHP',
  maximumFractionDigits: 0
});

const seasonLabels = {
  high: 'High',
  low: 'Low',
  gradual: 'Gradual rise'
};

function SeasonBadge({ season }) {
  return <span className={`badge client-season-badge client-season-${season}`}>{seasonLabels[season]}</span>;
}

function SalesRevenueChart({ forecast, monthlyAverage }) {
  const width = 960;
  const height = 340;
  const left = 76;
  const right = 22;
  const top = 26;
  const bottom = 68;
  const maxRevenue = 1_600_000;
  const plotWidth = width - left - right;
  const plotHeight = height - top - bottom;
  const step = plotWidth / forecast.length;
  const barWidth = Math.min(38, step * 0.58);
  const ticks = [0, 500_000, 1_000_000, 1_500_000];
  const yFor = (revenue) => top + plotHeight - (revenue / maxRevenue) * plotHeight;
  const tickLabel = (revenue) => revenue === 0 ? '₱0' : `₱${(revenue / 1_000_000).toFixed(revenue % 1_000_000 ? 1 : 0)}M`;

  return (
    <div className="client-sales-chart-card">
      <div className="client-sales-chart-heading">
        <div className="client-sales-section-title">12-month sales forecast</div>
        <p>Estimated monthly revenue in Philippine pesos</p>
      </div>
      <div className="client-sales-chart-scroll">
        <svg
          className="client-sales-chart"
          viewBox={`0 0 ${width} ${height}`}
          role="img"
          aria-labelledby="client-sales-chart-title client-sales-chart-description"
        >
          <title id="client-sales-chart-title">Estimated monthly sales revenue for the next 12 months</title>
          <desc id="client-sales-chart-description">
            Bars show client-estimate-based monthly revenue. Orange bars are high season, gray bars are low season,
            and blue bars are gradual-rise months. A dashed line marks the 1.25 million peso monthly average.
          </desc>
          {ticks.map((tick) => {
            const y = yFor(tick);
            return (
              <g key={tick} aria-hidden="true">
                <line className="client-sales-chart-grid" x1={left} x2={width - right} y1={y} y2={y} />
                <text className="client-sales-chart-axis" x={left - 10} y={y + 4} textAnchor="end">{tickLabel(tick)}</text>
              </g>
            );
          })}
          <line
            className="client-sales-chart-average"
            x1={left}
            x2={width - right}
            y1={yFor(monthlyAverage)}
            y2={yFor(monthlyAverage)}
          />
          <text
            className="client-sales-chart-average-label"
            x={width - right - 4}
            y={yFor(monthlyAverage) - 7}
            textAnchor="end"
          >
            ₱1.25M monthly average
          </text>
          {forecast.map((month, index) => {
            const x = left + step * index + step / 2;
            const y = yFor(month.revenue);
            const [year, monthNumber] = month.period.split('-').map(Number);
            const shortMonth = new Intl.DateTimeFormat('en', { month: 'short', timeZone: 'UTC' })
              .format(new Date(Date.UTC(year, monthNumber - 1, 1)));
            return (
              <g key={month.period}>
                <rect
                  className={`client-sales-chart-bar client-sales-chart-bar-${month.season}`}
                  x={x - barWidth / 2}
                  y={y}
                  width={barWidth}
                  height={top + plotHeight - y}
                  rx="4"
                >
                  <title>{`${month.month}: ${pesoFormat.format(month.revenue)} estimated sales, ${seasonLabels[month.season]} season`}</title>
                </rect>
                <text className="client-sales-chart-value" x={x} y={y - 8} textAnchor="middle">
                  {`₱${(month.revenue / 1_000_000).toFixed(2)}M`}
                </text>
                <text className="client-sales-chart-month" x={x} y={top + plotHeight + 22} textAnchor="middle">
                  {shortMonth}
                </text>
                {(monthNumber === 1 || index === 0) ? (
                  <text className="client-sales-chart-year" x={x} y={top + plotHeight + 40} textAnchor="middle">
                    {year}
                  </text>
                ) : null}
              </g>
            );
          })}
        </svg>
      </div>
      <div className="client-sales-chart-legend" aria-label="Chart legend">
        <span><i className="client-sales-legend-swatch client-sales-legend-high" />High season</span>
        <span><i className="client-sales-legend-swatch client-sales-legend-low" />Low season</span>
        <span><i className="client-sales-legend-swatch client-sales-legend-gradual" />Gradual rise</span>
        <span><i className="client-sales-legend-average" />₱1.25M monthly average</span>
      </div>
    </div>
  );
}

export default function ClientSalesForecast({ onOpenForecast, compact = false }) {
  const { forecast, monthlyAverage, categories } = buildClientSalesForecast();
  const nextHighMonth = forecast.find((month) => month.season === 'high');
  const nextMonth = forecast[0];
  const monthlyEstimateAnnualized = CLIENT_MONTHLY_SALES_ESTIMATE * 12;

  return (
    <section className={`card client-sales-forecast${compact ? ' client-sales-forecast-compact' : ''}`}
      aria-label="Client-estimated seasonal sales forecast">
      <div className="client-sales-forecast-heading">
        <div>
          <div className="card-title">Client-estimated seasonal sales outlook</div>
          <p className="client-sales-caption">12-month planning estimate · not audited actuals</p>
        </div>
        {compact ? <button className="btn btn-secondary btn-sm" type="button" onClick={onOpenForecast}>Full forecast</button> : null}
      </div>

      <div className="client-sales-discrepancy" role="note">
        Planning basis: <strong>{pesoFormat.format(CLIENT_ANNUAL_SALES_ESTIMATE)} per year</strong> equals
        {' '}{pesoFormat.format(monthlyAverage)} per month. The separate {pesoFormat.format(CLIENT_MONTHLY_SALES_ESTIMATE)}
        {' '}monthly estimate annualizes to {pesoFormat.format(monthlyEstimateAnnualized)}—20% higher.
        This outlook uses the annual figure pending confirmation.
      </div>

      {compact ? (
        <>
          <div className="client-sales-next-month">
            <div>
              <span className="client-sales-label">Next forecast month</span>
              <strong>{nextMonth.month}</strong>
            </div>
            <SeasonBadge season={nextMonth.season} />
            <strong>{pesoFormat.format(nextMonth.revenue)}</strong>
          </div>
          <p className="client-sales-action">{nextMonth.stockGuidance}</p>
          {nextHighMonth ? (
            <p className="client-sales-action">
              Next high-demand month: <strong>{nextHighMonth.month}</strong>.
              {' '}Review stock early and replenish only products that need it.
            </p>
          ) : null}
        </>
      ) : (
        <>
          <div className="client-sales-history" aria-label="Client-estimated historical monthly sales">
            {[
              ['2020–2022', '₱700K–₱1M', 'Pandemic low'],
              ['2023', '₱1.5M', 'Monthly estimate'],
              ['2024', '₱2.5M', 'Monthly estimate'],
              ['2025', '₱1.5M', 'Monthly estimate']
            ].map(([period, value, label]) => (
              <div className="client-sales-history-item" key={period}>
                <span>{period}</span>
                <strong>{value}</strong>
                <small>{label}</small>
              </div>
            ))}
          </div>
          <p className="client-sales-caption">
            The estimates show recovery after the pandemic, a 2024 peak, then a return to the 2023 monthly level in 2025.
            The client also estimates about ₱15M in yearly sales; confirm the conflicting monthly/annual totals before budgeting.
          </p>

          <div className="client-sales-section-title">Estimated sales mix at the ₱15M annual planning level</div>
          <div className="client-sales-categories">
            {categories.map((category) => (
              <div className="client-sales-category" key={category.name}>
                <span>{category.name}</span>
                <strong>{Math.round(category.share * 100)}%</strong>
                <small>{pesoFormat.format(category.annualRevenue)} / year</small>
                <small>{pesoFormat.format(category.monthlyAverageRevenue)} / average month</small>
              </div>
            ))}
          </div>

          <SalesRevenueChart forecast={forecast} monthlyAverage={monthlyAverage} />

          <div className="client-sales-section-title">12-month revenue and stock-readiness outlook</div>
          <div className="client-sales-table-wrap">
            <table className="data-table client-sales-table">
              <thead>
                <tr><th>Month</th><th>Season</th><th>Estimated sales</th><th>Vs. ₱1.25M monthly average</th><th>Category forecast</th><th>Stock action</th></tr>
              </thead>
              <tbody>
                {forecast.map((month) => (
                  <tr key={month.period}>
                    <td>{month.month}</td>
                    <td><SeasonBadge season={month.season} /></td>
                    <td>{pesoFormat.format(month.revenue)}</td>
                    <td>{month.varianceFromAverage > 0 ? '+' : ''}{Math.round(month.varianceFromAverage)}%</td>
                    <td>
                      <details className="client-sales-breakdown">
                        <summary>Show category split</summary>
                        <ul>
                          {month.categoryRevenue.map((category) => (
                            <li key={category.name}>
                              <span>{category.name} ({Math.round(category.share * 100)}%)</span>
                              <strong>{pesoFormat.format(category.revenue)}</strong>
                            </li>
                          ))}
                        </ul>
                      </details>
                    </td>
                    <td>{month.stockGuidance}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <p className="client-sales-method">
            Seasonal values use normalized planning weights (high 1.15, low 0.85, gradual rise 1.00) so the 12-month
            forecast totals ₱15M. These weights are assumptions because the client supplied seasonal labels, not monthly
            percentages. Revenue estimates cannot determine product reorder quantities.
          </p>
        </>
      )}
    </section>
  );
}
