import test from 'node:test';
import assert from 'node:assert/strict';
import { serializeCsv } from './csv.js';

test('CSV escapes quotes, commas, and line breaks and preserves numeric values', () => {
  const csv = serializeCsv(
    ['Name', 'Description', 'Amount'],
    [['Supplier, Inc.', 'Line "one"\r\nLine two', 1250.5]],
  );

  assert.equal(
    csv,
    '\uFEFFName,Description,Amount\r\n"Supplier, Inc.","Line ""one""\r\nLine two",1250.5\r\n',
  );
});

test('CSV prefixes formula-like text to reduce spreadsheet injection risk', () => {
  const csv = serializeCsv(['Product', 'Deficit'], [['=HYPERLINK("x")', -3]]);

  assert.equal(csv, '\uFEFFProduct,Deficit\r\n"\'=HYPERLINK(""x"")",-3\r\n');
});

test('CSV handles missing values as empty cells', () => {
  assert.equal(serializeCsv(['Name', 'Contact'], [['Item', null]]), '\uFEFFName,Contact\r\nItem,\r\n');
});
