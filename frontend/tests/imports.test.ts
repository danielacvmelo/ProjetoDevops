import assert from 'node:assert/strict'
import test from 'node:test'
import { formatPercent, statusLabel, summary, validatePdf } from '../src/domain/imports.ts'
import type { ImportItem } from '../src/domain/imports.ts'
import { request } from '../src/services/api.ts'

test('aceita PDF até 10 MB e rejeita ausência, vazio, extensão diferente e excesso', () => {
  assert.equal(validatePdf({ name: 'Fornecedor_1.PDF', size: 10 * 1024 * 1024 }), '')
  assert.notEqual(validatePdf(null), '')
  assert.notEqual(validatePdf({ name: 'arquivo.pdf', size: 0 }), '')
  assert.notEqual(validatePdf({ name: 'arquivo.txt', size: 100 }), '')
  assert.notEqual(validatePdf({ name: 'arquivo.pdf', size: 10 * 1024 * 1024 + 1 }), '')
})

test('envia PDF como multipart sem definir Content-Type manualmente', async t => {
  const body = new FormData()
  body.append('supplierId', 'fornecedor-1')
  body.append('file', new File(['%PDF-1.7'], 'Fornecedor_1.pdf', { type: 'application/pdf' }))
  t.mock.method(globalThis, 'fetch', async (url: string, options: RequestInit) => {
    assert.equal(url, '/api/imports')
    assert.equal(options.method, 'POST')
    assert.equal((options.headers as Record<string, string>)['Content-Type'], undefined)
    assert.equal(options.body, body)
    return Response.json({ batch: { id: 'importacao-1' }, items: [] })
  })
  const result = await request<{ batch: { id: string } }>('/imports', { method: 'POST', body })
  assert.equal(result.batch.id, 'importacao-1')
})

test('correção preserva campos ausentes e confirmação não reenvia o arquivo', async t => {
  const body = { reference: '', description: 'Açúcar', unit: '', packaging: 'ATACADO', quantity: null, price: 32, productId: 'produto-1' }
  t.mock.method(globalThis, 'fetch', async (_url: string, options: RequestInit) => {
    if (options.method === 'PUT') assert.deepEqual(JSON.parse(options.body as string), body)
    else assert.equal(options.body, undefined)
    return Response.json({ batch: { status: 'PENDENTE' }, items: [] })
  })
  await request('/imports/1/items/2', { method: 'PUT', body: JSON.stringify(body) })
  await request('/imports/1/confirm', { method: 'POST' })
})

test('resume resultados sem confundir itens pendentes e confirmados', () => {
  const items = ['NOVO', 'PENDENTE', 'AUMENTOU', 'NOVO'].map(classification => ({ classification }) as ImportItem)
  assert.deepEqual(summary(items), { NOVO: 2, PENDENTE: 1, AUMENTOU: 1 })
  assert.deepEqual(summary([]), {})
  assert.equal(statusLabel('DUPLICADA'), 'Arquivo duplicado')
  assert.equal(statusLabel('SEM_ALTERACAO'), '= Sem alteração')
})

test('formata variação nula, positiva, negativa e zero sem inventar percentual', () => {
  assert.equal(formatPercent(null), '—')
  assert.equal(formatPercent(6.06), '+6,06%')
  assert.equal(formatPercent(-6.67), '-6,67%')
  assert.equal(formatPercent(0), '0,00%')
})
