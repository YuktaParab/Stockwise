import test from 'node:test';
import assert from 'node:assert/strict';
import { buildForecastChartData, formatForecastNumber, formatForecastPercent } from './forecast.js';

test('forecast chart keeps actuals and predictions on separate date-aligned series', () => {
  const chartData = buildForecastChartData(
    [
      { weekStart: '2025-01-06', quantity: 12 },
      { weekStart: '2025-01-13', quantity: 0 },
    ],
    [
      { weekStart: '2025-01-20', quantity: 9.5 },
    ],
  );

  assert.deepEqual(chartData, [
    { weekStart: '2025-01-06', actualDemand: 12, predictedDemand: null },
    { weekStart: '2025-01-13', actualDemand: 0, predictedDemand: null },
    { weekStart: '2025-01-20', actualDemand: null, predictedDemand: 9.5 },
  ]);
});

test('forecast formatters show unavailable metrics instead of fabricated zeroes', () => {
  assert.equal(formatForecastNumber(null), 'Unavailable');
  assert.equal(formatForecastNumber(7.25, ' units'), '7.25 units');
  assert.equal(formatForecastPercent(0.2), '20.0%');
});
