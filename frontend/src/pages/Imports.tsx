import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import type { Product, Supplier } from '../domain/cadastros'
import { formatMoney } from '../domain/cadastros'
import type { ImportBatch, ImportItem, ImportView, PriceRecord } from '../domain/imports'
import { canConfirm, extractionLabel, formatDate, statusLabel, summary, validateDocument } from '../domain/imports'
import { useApiList } from '../hooks/useApiList'
import { request } from '../services/api'
import DocumentPreview from '../components/DocumentPreview'
import ImportItemEditor from '../components/ImportItemEditor'
import PriceTable from '../components/PriceTable'

export default function Imports() {
  const batches = useApiList<ImportBatch>('/imports')
  const products = useApiList<Product>('/products')
  const suppliers = useApiList<Supplier>('/suppliers')
  const [supplierId, setSupplierId] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [view, setView] = useState<ImportView | null>(null)
  const [editing, setEditing] = useState<ImportItem | null>(null)
  const [records, setRecords] = useState<PriceRecord[]>([])
  const [historyError, setHistoryError] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const fileInput = useRef<HTMLInputElement>(null)
  const loading = batches.loading || products.loading || suppliers.loading
  const loadError = batches.error || products.error || suppliers.error
  const ready = view?.items.filter(canConfirm).length ?? 0
  const createdProducts = new Set(view?.items.filter(item => item.productCreated).map(item => item.productId)).size
  const supplierName = (id: string) => suppliers.items.find(item => item.id === id)?.name || id
  const productName = (id: string) => products.items.find(item => item.id === id)?.name || id

  function reload() {
    batches.reload()
    products.reload()
    suppliers.reload()
  }

  async function loadHistory(id: string) {
    setHistoryError('')
    try {
      setRecords(await request<PriceRecord[]>(`/imports/history?importId=${encodeURIComponent(id)}`))
    } catch (error) {
      setHistoryError(error instanceof Error ? error.message : 'Não foi possível carregar o histórico.')
    }
  }

  async function open(id: string) {
    if (busy) return
    setBusy(true)
    setError('')
    setMessage('')
    try {
      const next = await request<ImportView>(`/imports/${id}`)
      setView(next)
      setEditing(null)
      setRecords([])
      await loadHistory(id)
    } catch (error) {
      setError(error instanceof Error ? error.message : 'Não foi possível abrir a importação.')
    } finally {
      setBusy(false)
    }
  }

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const validation = supplierId ? validateDocument(file) : 'Selecione um fornecedor.'
    setError(validation)
    setMessage('')
    if (validation || !file) return
    setBusy(true)
    const data = new FormData()
    data.append('supplierId', supplierId)
    data.append('file', file)
    try {
      const next = await request<ImportView>('/imports', { method: 'POST', body: data }, 120000)
      setView(next)
      setRecords([])
      setHistoryError('')
      setEditing(null)
      batches.reload()
      products.reload()
      setFile(null)
      if (fileInput.current) fileInput.current.value = ''
      setMessage(next.batch.status === 'FALHA' || next.batch.status === 'DUPLICADA' ? 'Tentativa registrada. Confira o resultado abaixo.' : 'Documento recebido. Confira os itens antes de confirmar.')
    } catch (error) {
      setError(error instanceof Error ? error.message : 'Não foi possível enviar o documento.')
      batches.reload()
    } finally {
      setBusy(false)
    }
  }

  async function confirm() {
    if (!view || busy || editing || !ready) return
    setBusy(true)
    setError('')
    setMessage('')
    try {
      const next = await request<ImportView>(`/imports/${view.batch.id}/confirm`, { method: 'POST' }, 60000)
      setView(next)
      batches.reload()
      setMessage(next.batch.status === 'CONCLUIDA' ? 'Importação concluída. Histórico preservado.' : 'Itens válidos confirmados. As pendências continuam fora do histórico.')
      setRecords([])
      await loadHistory(next.batch.id)
    } catch (error) {
      setError(error instanceof Error ? error.message : 'Não foi possível confirmar a importação.')
    } finally {
      setBusy(false)
    }
  }

  async function reprocess() {
    if (!view || busy || editing || view.items.some(item => item.confirmed)) return
    if (!window.confirm('Extrair novamente substituirá os itens desta tentativa e suas alterações de conferência. O arquivo original será preservado. Continuar?')) return
    setBusy(true)
    setError('')
    setMessage('')
    try {
      const next = await request<ImportView>(`/imports/${view.batch.id}/reprocess`, { method: 'POST' }, 120000)
      setView(next)
      setRecords([])
      setHistoryError('')
      batches.reload()
      products.reload()
      setMessage('Nova extração finalizada. Confira os itens e os produtos identificados.')
    } catch (error) {
      setError(error instanceof Error ? error.message : 'Não foi possível extrair novamente.')
    } finally {
      setBusy(false)
    }
  }

  return <>
    <div className="page-heading"><div><p className="breadcrumb">Compras</p><h1>Importação de documentos</h1><p>Envie PDFs ou fotos das tabelas de preços e confira os dados antes de registrar o histórico.</p></div></div>
    {loadError && <div className="load-error"><p role="alert" className="error">{loadError}</p><button type="button" disabled={busy} onClick={reload}>Tentar carregar novamente</button></div>}
    {loading && <p role="status">Carregando cadastros e importações...</p>}
    <section className="panel editor" aria-labelledby="upload-title">
      <h2 id="upload-title">Enviar tabela de preços</h2>
      <form onSubmit={upload}>
        <fieldset className="fields" disabled={busy || !!editing || loading || !!loadError}>
          <label className="field">Fornecedor<select required value={supplierId} onChange={e => setSupplierId(e.target.value)}><option value="">Selecione</option>{suppliers.items.map(supplier => <option key={supplier.id} value={supplier.id}>{supplier.name}</option>)}</select></label>
          <label className="field">PDF, JPG ou PNG, até 10 MB<input ref={fileInput} required type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={e => setFile(e.target.files?.[0] ?? null)} /></label>
        </fieldset>
        <p className="help">Aceita PDFs com texto, PDFs escaneados e fotos legíveis. Os produtos reconhecidos são localizados ou cadastrados automaticamente para conferência. Fotografe a tabela inteira, de frente e sem reflexos. O processamento pode levar até dois minutos.</p>
        {!loading && !suppliers.items.length && !loadError && <p>Cadastre um fornecedor na tela Fornecedores para começar.</p>}
        <div className="form-actions"><button type="submit" className="primary" disabled={busy || !!editing || loading || !!loadError || !suppliers.items.length}>{busy ? 'Processando...' : 'Enviar documento'}</button></div>
      </form>
    </section>
    {error && <p className="error" role="alert">{error}</p>}
    <p className="feedback" role="status">{message}</p>
    {view && <section className="import-detail" aria-busy={busy} aria-labelledby="import-title">
      <div className="panel editor">
        <div className="section-heading"><div><h2 id="import-title">Conferência: {view.batch.fileName}</h2><p>{supplierName(view.batch.supplierId)} · {formatDate(view.batch.createdAt)} · {view.batch.itemCount} itens</p></div><span className={`status ${view.batch.status.toLowerCase()}`}>{statusLabel(view.batch.status)}</span></div>
        <p className="help">Identificador: {view.batch.id}</p>
        <p>Leitura: {extractionLabel(view.batch.extractionMethod)}</p>
        {view.batch.extractionWarning && <p className="help">{view.batch.extractionWarning}</p>}
        <DocumentPreview key={view.batch.id} batch={view.batch} />
        {createdProducts > 0 && <p className="feedback">{createdProducts} produto(s) cadastrado(s) automaticamente. Complete os campos ausentes e confira os dados na tela Produtos.</p>}
        {view.batch.error && <p className="error" role="alert">{view.batch.error}</p>}
        {view.batch.duplicateOf && <p>O arquivo já foi recebido. <button type="button" disabled={busy} onClick={() => open(view.batch.duplicateOf!)}>Abrir importação original</button></p>}
        <div className="import-summary" aria-label="Resumo dos resultados">{Object.entries(summary(view.items)).map(([status, count]) => <span key={status} className={`status ${status.toLowerCase()}`}>{statusLabel(status)}: {count}</span>)}</div>
        <p className="help">Cada coluna de preço é uma modalidade separada. Confira descrição, unidade, embalagem e preço no documento original. Itens lidos de imagem precisam ser conferidos e salvos individualmente antes de confirmar. Itens confirmados não podem ser editados.</p>
        <div className="form-actions"><button type="button" onClick={reprocess} disabled={busy || !!editing || view.items.some(item => item.confirmed) || view.batch.status === 'DUPLICADA'}>Extrair novamente</button><button className="primary" type="button" onClick={confirm} disabled={busy || !!editing || !ready || ['FALHA', 'DUPLICADA'].includes(view.batch.status)}>Confirmar {ready} item(ns) válido(s)</button></div>
      </div>
      {!!view.absentItems?.length && <section className="panel editor">
        <h2>Apresentações ausentes nesta tabela</h2>
        <p>Constavam na tabela anterior concluída deste fornecedor. O último preço válido continua no histórico.</p>
        <ul>{view.absentItems.map(item => <li key={item.id}>{item.description} · {item.unit} · {item.packaging}{item.quantity !== null && ` · Quantidade: ${item.quantity}`}{item.reference && ` · Ref. ${item.reference}`} · Último preço nessa tabela: {formatMoney(item.price!)}</li>)}</ul>
      </section>}
      {editing && <ImportItemEditor key={editing.id} item={editing} products={products.items} onBusy={setBusy} onCancel={() => setEditing(null)} onSave={next => { setView(next); setEditing(null); setMessage('Conferência salva. Confira o status antes de confirmar.'); batches.reload(); products.reload() }} />}
      {!!view.items.length && <div className="panel table-container"><table className="import-table"><thead><tr><th scope="col">Item do fornecedor</th><th scope="col">Apresentação</th><th scope="col">Preço</th><th scope="col">Produto interno</th><th scope="col">Situação</th><th scope="col">Ações</th></tr></thead><tbody>{view.items.map(item => <tr key={item.id}>
        <td><strong>{item.description || 'Linha não reconhecida'}</strong><small>Referência: {item.reference || 'Não informada'}</small><details><summary>Ver texto extraído</summary><p className="source-line">{item.rawLine}</p></details></td>
        <td>{item.packaging || 'Não informada'}<small>Unidade: {item.unit || 'Não informada'} · Quantidade: {item.quantity === null ? 'Não informada' : item.quantity.toLocaleString('pt-BR')}</small></td>
        <td className="import-price">{item.price === null ? 'Não informado' : formatMoney(item.price)}</td><td>{item.productId ? productName(item.productId) : 'Aguardando identificação'}{item.productCreated && <small>Cadastro criado para conferência</small>}</td>
        <td><span className={`status ${item.classification.toLowerCase()}`}>{statusLabel(item.classification)}</span>{item.reviewRequired && !item.confirmed && <p className="help">Conferência necessária.</p>}{item.error && <p className="item-error">{item.error}</p>}{item.reviewRequired && item.extractionWarning && !item.error.includes(item.extractionWarning) && <p className="help">{item.extractionWarning}</p>}</td>
        <td>{item.confirmed ? 'Confirmado' : <button type="button" className="text-button" disabled={busy || !!editing} aria-label={`Conferir ${item.description || 'item'} ${item.packaging}`} onClick={() => { setEditing(item); setMessage('') }}>Conferir</button>}</td>
      </tr>)}</tbody></table></div>}
      <section className="panel history-section" aria-labelledby="comparison-title"><h2 id="comparison-title">Preços confirmados desta importação</h2>{historyError ? <div className="editor"><p className="error" role="alert">{historyError}</p><button type="button" disabled={busy} onClick={() => open(view.batch.id)}>Recarregar resultados</button></div> : <PriceTable records={records} productName={productName} presentation={record => { const item = view.items.find(item => item.id === record.itemId); return item ? `${item.description} · ${item.unit} · ${item.packaging}` : record.itemId }} />}</section>
    </section>}
    <section className="panel history-section" aria-labelledby="imports-title"><div className="section-heading"><h2 id="imports-title">Importações recebidas</h2><button type="button" disabled={busy || loading} onClick={reload}>Atualizar lista</button></div><div className="table-container"><table><thead><tr><th scope="col">Data</th><th scope="col">Arquivo e fornecedor</th><th scope="col">Itens</th><th scope="col">Status</th><th scope="col">Ações</th></tr></thead><tbody>{batches.items.map(batch => <tr key={batch.id}><td>{formatDate(batch.createdAt)}</td><td>{batch.fileName}<small>{supplierName(batch.supplierId)}</small></td><td>{batch.itemCount}</td><td><span className={`status ${batch.status.toLowerCase()}`}>{statusLabel(batch.status)}</span></td><td><button type="button" className="text-button" disabled={busy || !!editing} onClick={() => open(batch.id)} aria-label={`Abrir ${batch.fileName} ${formatDate(batch.createdAt)}`}>Abrir</button></td></tr>)}</tbody></table></div>{!loading && !loadError && !batches.items.length && <p className="empty">Nenhuma importação recebida.</p>}</section>
  </>
}
