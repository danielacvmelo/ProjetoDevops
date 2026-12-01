import assert from 'node:assert/strict'
import test from 'node:test'
import { canConfirm, formatPercent, statusLabel, summary, validateDocument } from '../src/domain/imports.ts'
import type { ImportItem } from '../src/domain/imports.ts'
import { request } from '../src/services/api.ts'

test('aceita PDF, JPG, JPEG e PNG até 10 MB, inclusive extensões maiúsculas', () => {
  for (const extension of ['PDF', 'JPG', 'JPEG', 'PNG']) {
    assert.equal(validateDocument({ name: `Fornecedor.${extension}`, size: 10 * 1024 * 1024 }), '')
  }
})

test('rejeita ausência, arquivo vazio, formato incompatível e excesso de tamanho', () => {
  assert.notEqual(validateDocument(null), '')
  for (const extension of ['pdf', 'jpg', 'jpeg', 'png']) {
    assert.notEqual(validateDocument({ name: `arquivo.${extension}`, size: 0 }), '')
    assert.notEqual(validateDocument({ name: `arquivo.${extension}`, size: 10 * 1024 * 1024 + 1 }), '')
  }
  for (const name of ['arquivo.txt', 'foto.gif', 'foto.heic', 'foto.jpg.exe', 'sem-extensao']) {
    assert.notEqual(validateDocument({ name, size: 100 }), '')
  }
})

test('envia documentos como multipart preservando bytes e deixando o navegador definir Content-Type', async t => {
  t.mock.method(globalThis, 'fetch', async (url: string, options: RequestInit) => {
    assert.equal(url, '/api/imports')
    assert.equal(options.method, 'POST')
    assert.equal((options.headers as Record<string, string>)['Content-Type'], undefined)
    const body = options.body as FormData
    assert.equal(body.get('supplierId'), 'fornecedor-1')
    assert.equal(await (body.get('file') as File).text(), 'bytes originais do documento')
    return Response.json({ batch: { id: 'importacao-1' }, items: [] })
  })
  for (const [name, type] of [['tabela.pdf', 'application/pdf'], ['foto.jpg', 'image/jpeg'], ['foto.jpeg', 'image/jpeg'], ['foto.png', 'image/png']]) {
    const body = new FormData()
    body.append('supplierId', 'fornecedor-1')
    body.append('file', new File(['bytes originais do documento'], name, { type }))
    const result = await request<{ batch: { id: string } }>('/imports', { method: 'POST', body }, 120000)
    assert.equal(result.batch.id, 'importacao-1')
  }
})

test('OCR exige conferência mesmo com produto vinculado, preço e ausência de erro', () => {
  const item = { confirmed: false, error: '', reviewRequired: true, productId: 'produto-1', price: 32 } as ImportItem
  assert.equal(canConfirm(item), false)
  assert.equal(canConfirm({ ...item, reviewRequired: false }), true)
  assert.equal(canConfirm({ ...item, reviewRequired: false, confirmed: true }), false)
  assert.equal(canConfirm({ ...item, reviewRequired: false, error: 'Informe a unidade.' }), false)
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
