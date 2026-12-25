function MetricCard({ label, icon, accent, value, isUnavailable, isLoading }) {
  const displayValue = value === null || value === undefined ? '—' : value;

  return (
    <article className={`metric-card metric-card--${accent}`}>
      <div className="metric-card-top">
        <span className="metric-label">{label}</span>
        <span className="metric-icon" aria-hidden="true">
          {icon}
        </span>
      </div>
      <div className="metric-value" aria-label={`${label}: ${displayValue}`}>
        {displayValue}
      </div>
      <div className="metric-footnote">
        <span className={`placeholder-dot${isUnavailable ? ' is-unavailable' : ''}`} />
        {isUnavailable
          ? 'Inventory data unavailable'
          : isLoading
            ? 'Loading live inventory data'
            : 'Live inventory data'}
      </div>
    </article>
  );
}

export default MetricCard;
