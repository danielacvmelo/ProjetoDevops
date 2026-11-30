import { useState } from 'react'
import type { FormEvent } from 'react'
import Field from './Field'
import type { Product } from '../domain/cadastros'
import type { ImportItem, ImportView } from '../domain/imports'
import { request } from '../services/api'

type Props = { item: ImportItem; products: Product[]; onSave: (view: ImportView) => void; onCancel: () => void; onBusy: (busy: boolean) => void }

export default function ImportItemEditor({ item, products, onSave, onCancel, onBusy }: Props) {
  const [draft, setDraft] = useState(item)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  function change<K extends keyof ImportItem>(key: K, value: ImportItem[K]) {
    setDraft(current => ({ ...current, [key]: value }))
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (saving) return
    setSaving(true)
    onBusy(true)
    setError('')
    try {
      const { reference, description, unit, packaging, quantity, price, productId, category } = draft
      const view = await request<ImportView>(`/imports/${item.importId}/items/${item.id}`, {
        method: 'PUT', body: JSON.stringify({ reference: reference.trim(), description: description.trim(), unit: unit.trim(), packaging: packaging.trim(), quantity, price, productId, category: category.trim() }),
      })
      onSave(view)
    } catch (error) {
      setError(error instanceof Error ? error.message : 'Não foi possível salvar o item.')
    } finally {
      setSaving(false)
      onBusy(false)
    }
  }

  return <section className="panel editor" aria-labelledby="item-editor-title">
    <h2 id="item-editor-title">Conferir item: {item.description || 'Linha não reconhecida'}</h2>
    <p className="source-line"><strong>Texto extraído do documento:</strong> {item.rawLine}</p>
    {item.reviewRequired && <p className="help">Confira todos os campos no documento original. Ao salvar, você registra essa conferência. Complete os dados ausentes e corrija possíveis erros de leitura.</p>}
    <form onSubmit={submit}>
      <fieldset className="fields" disabled={saving}>
        <Field label="Referência" maxLength={80} value={draft.reference} onChange={e => change('reference', e.target.value)} />
        <Field label="Descrição" autoFocus maxLength={300} value={draft.description} onChange={e => change('description', e.target.value)} />
        <Field label="Categoria, se informada" maxLength={100} value={draft.category} onChange={e => change('category', e.target.value)} />
        <Field label="Unidade" maxLength={30} placeholder="Informe somente após conferir" value={draft.unit} onChange={e => change('unit', e.target.value)} />
        <Field label="Embalagem ou modalidade" maxLength={100} value={draft.packaging} onChange={e => change('packaging', e.target.value)} />
        <Field label="Quantidade, se informada" type="number" step="0.001" value={draft.quantity ?? ''} onChange={e => change('quantity', Number.isNaN(e.target.valueAsNumber) ? null : e.target.valueAsNumber)} />
        <Field label="Preço (R$)" type="number" step="0.01" value={draft.price ?? ''} onChange={e => change('price', Number.isNaN(e.target.valueAsNumber) ? null : e.target.valueAsNumber)} />
        <label className="field">Produto interno<select value={draft.productId ?? ''} onChange={e => change('productId', e.target.value || null)}><option value="">Localizar ou criar automaticamente</option>{products.map(product => <option key={product.id} value={product.id}>{product.name}{product.code ? ` (${product.code})` : ''}</option>)}</select></label>
      </fieldset>
      <p className="help">Dados incompletos podem ser salvos como pendentes. Somente itens válidos entram no histórico ao confirmar.</p>
      {item.sourceDetails && <details><summary>Ver dados das colunas de origem</summary><p className="source-line">{item.sourceDetails}</p></details>}
      {error && <p className="error" role="alert">{error}</p>}
      <div className="form-actions"><button type="button" disabled={saving} onClick={onCancel}>Cancelar</button><button className="primary" type="submit" disabled={saving}>{saving ? 'Salvando...' : 'Salvar conferência'}</button></div>
    </form>
  </section>
}
