export function buildForecastChartData(historicalDemand = [], weeklyForecast = []) {
  const points = new Map();

  historicalDemand.forEach((point) => {
    points.set(point.weekStart, {
      weekStart: point.weekStart,
      actualDemand: point.quantity,
      predictedDemand: null,
    });
  });

  weeklyForecast.forEach((point) => {
    const existing = points.get(point.weekStart) || {
      weekStart: point.weekStart,
      actualDemand: null,
      predictedDemand: null,
    };
    existing.predictedDemand = point.quantity;
    points.set(point.weekStart, existing);
  });

  return [...points.values()].sort((left, right) => left.weekStart.localeCompare(right.weekStart));
}

export function formatForecastNumber(value, suffix = '') {
  return value == null || !Number.isFinite(Number(value))
    ? 'Unavailable'
    : `${Number(value).toLocaleString(undefined, { maximumFractionDigits: 2 })}${suffix}`;
}

export function formatForecastPercent(value) {
  return value == null || !Number.isFinite(Number(value))
    ? 'Unavailable'
    : `${(Number(value) * 100).toFixed(1)}%`;
}
