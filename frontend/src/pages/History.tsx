import { useState } from 'react'
import type { Product, Supplier } from '../domain/cadastros'
import type { ImportBatch, ImportItem, ImportView, PriceRecord } from '../domain/imports'
import { formatDate } from '../domain/imports'
import { useApiList } from '../hooks/useApiList'
import PriceTable from '../components/PriceTable'
import DocumentPreview from '../components/DocumentPreview'
import SupplierQuotes from '../components/SupplierQuotes'
import { request } from '../services/api'

export default function History() {
  const [productId, setProductId] = useState('')
  const [supplierId, setSupplierId] = useState('')
  const [importId, setImportId] = useState('')
  const [detail, setDetail] = useState<{ view: ImportView; item: ImportItem } | null>(null)
  const [detailError, setDetailError] = useState('')
  const [busy, setBusy] = useState(false)
  const [quoteRefresh, setQuoteRefresh] = useState(0)
  const records = useApiList<PriceRecord>('/imports/history')
  const products = useApiList<Product>('/products')
  const suppliers = useApiList<Supplier>('/suppliers')
  const batches = useApiList<ImportBatch>('/imports')
  const loading = records.loading || products.loading || suppliers.loading || batches.loading
  const error = records.error || products.error || suppliers.error || batches.error
  const filtered = records.items.filter(record => (!productId || record.productId === productId) && (!supplierId || record.supplierId === supplierId) && (!importId || record.importId === importId))
  const supplierName = (id: string) => suppliers.items.find(supplier => supplier.id === id)?.name || id

  async function showPresentation(record: PriceRecord) {
    setBusy(true)
    setDetail(null)
    setDetailError('')
    try {
      const view = await request<ImportView>(`/imports/${record.importId}`)
      const item = view.items.find(item => item.id === record.itemId)
      if (!item) throw new Error('Item original não encontrado.')
      setDetail({ view, item })
    } catch (error) {
      setDetailError(error instanceof Error ? error.message : 'Não foi possível consultar a apresentação.')
    } finally {
      setBusy(false)
    }
  }

  return <>
    <div className="page-heading"><div><p className="breadcrumb">Compras</p><h1>Histórico de preços</h1><p>Consulte os preços confirmados, na ordem em que foram registrados.</p></div><button type="button" disabled={loading} onClick={() => { records.reload(); products.reload(); suppliers.reload(); batches.reload(); setQuoteRefresh(value => value + 1) }}>Atualizar histórico</button></div>
    {error && <p className="error" role="alert">{error}</p>}
    <section className="panel editor" aria-label="Filtros do histórico"><div className="fields">
      <label className="field">Produto<select value={productId} onChange={e => setProductId(e.target.value)}><option value="">Todos os produtos</option>{products.items.map(product => <option key={product.id} value={product.id}>{product.name}</option>)}</select></label>
      <label className="field">Fornecedor<select value={supplierId} onChange={e => { setSupplierId(e.target.value); setImportId('') }}><option value="">Todos os fornecedores</option>{suppliers.items.map(supplier => <option key={supplier.id} value={supplier.id}>{supplier.name}</option>)}</select></label>
      <label className="field">Importação<select value={importId} onChange={e => setImportId(e.target.value)}><option value="">Todas as importações</option>{batches.items.filter(batch => !supplierId || batch.supplierId === supplierId).map(batch => <option key={batch.id} value={batch.id}>{batch.fileName} · {formatDate(batch.createdAt)} · {batch.id.slice(0, 8)}</option>)}</select></label>
    </div></section>
    {productId && <SupplierQuotes key={`${productId}:${quoteRefresh}`} productId={productId} supplierName={supplierName} />}
    {detailError && <p className="error" role="alert">{detailError}</p>}
    {busy && <p role="status">Consultando apresentação...</p>}
    {detail && <section className="panel editor" aria-label="Apresentação original"><h2>{detail.item.description}</h2><p>{detail.item.unit} · {detail.item.packaging}</p><p>Arquivo: {detail.view.batch.fileName} · Importação: {detail.view.batch.id}</p><p className="source-line">Texto extraído: {detail.item.rawLine}</p><DocumentPreview key={detail.view.batch.id} batch={detail.view.batch} /><button type="button" onClick={() => setDetail(null)}>Fechar apresentação</button></section>}
    <section className="panel" aria-label="Resultados do histórico" aria-busy={loading}>{loading ? <p className="empty" role="status">Carregando histórico...</p> : !error && <PriceTable records={filtered} productName={id => products.items.find(product => product.id === id)?.name || id} supplierName={supplierName} onDetails={showPresentation} busy={busy} />}</section>
  </>
}
