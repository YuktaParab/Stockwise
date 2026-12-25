export function formatDateDisplay(value, format = 'DD_MM_YYYY', includeTime = false) {
  if (!value) {
    return '—';
  }

  const dateOnly = /^\d{4}-\d{2}-\d{2}$/.test(value);
  const date = dateOnly ? new Date(`${value}T00:00:00`) : new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }

  const day = String(date.getDate()).padStart(2, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const year = String(date.getFullYear());
  let formattedDate;

  if (format === 'MM_DD_YYYY') {
    formattedDate = `${month}/${day}/${year}`;
  } else if (format === 'YYYY_MM_DD') {
    formattedDate = `${year}-${month}-${day}`;
  } else {
    formattedDate = `${day}/${month}/${year}`;
  }

  if (!includeTime || dateOnly) {
    return formattedDate;
  }
  return `${formattedDate}, ${date.toLocaleTimeString(undefined, {
    hour: '2-digit',
    minute: '2-digit',
  })}`;
}
