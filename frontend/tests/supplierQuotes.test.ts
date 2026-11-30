import assert from 'node:assert/strict'
import { test } from 'node:test'
import { compareSupplierQuotes, type SupplierQuote } from '../src/domain/supplierQuotes.ts'

const quote = (id: string, supplierId: string, price: number, fields: Partial<SupplierQuote> = {}): SupplierQuote => ({
  id, supplierId, importId: id, importedAt: '2026-11-30T10:00:00Z', unit: 'KG', packaging: 'Atacado', quantity: 1, price, ...fields,
})

test('compares only the latest prices for the same presentation and includes ties', () => {
  const groups = compareSupplierQuotes([
    quote('a-new', 'a', 15),
    quote('b-new', 'b', 12, { packaging: ' ATACADO ', unit: 'kg' }),
    quote('c-new', 'c', 12),
    quote('b-cx', 'b', 9, { packaging: 'Caixa', quantity: 12 }),
    quote('a-retail', 'a', 8, { packaging: 'Varejo' }),
    quote('a-5kg', 'a', 10, { quantity: 5 }),
    quote('a-old', 'a', 5),
  ])
  assert.equal(groups.length, 4)
  assert.equal(groups[0].bestPrice, 12)
  assert.deepEqual(groups[0].rows.map(({ quote }) => quote.id), ['b-new', 'c-new', 'a-new'])
  assert.ok(groups.slice(1).every(group => group.bestPrice === null))
})

test('does not highlight an unknown package size or an ambiguous supplier quote', () => {
  const groups = compareSupplierQuotes([
    quote('a-box', 'a', 10, { packaging: 'Preço Caixa', quantity: null }),
    quote('b-box', 'b', 15, { packaging: 'Preço Caixa', quantity: null }),
    quote('a-1', 'a', 10, { importId: 'same' }),
    quote('a-2', 'a', 11, { importId: 'same' }),
    quote('b-1', 'b', 13),
    quote('a-old', 'a', 14),
  ])
  assert.equal(groups[0].missingPackageQuantity, true)
  assert.ok(groups.every(group => group.bestPrice === null))
  assert.equal(groups[1].rows[0].conflicting, true)
})
