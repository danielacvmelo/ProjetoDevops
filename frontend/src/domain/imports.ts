export type ImportBatch = {
  id: string
  supplierId: string
  fileName: string
  createdAt: string
  status: string
  itemCount: number
  error: string
  duplicateOf: string | null
  mediaType: string
  extractionMethod: string
  extractionWarning: string
}

export type ImportItem = {
  id: string
  importId: string
  lineNumber: number
  rawLine: string
  reference: string
  description: string
  unit: string
  packaging: string
  quantity: number | null
  price: number | null
  productId: string | null
  confirmed: boolean
  classification: string
  error: string
  reviewRequired: boolean
  ocrConfidence: number | null
  extractionWarning: string
  productCreated: boolean
  category: string
  sourceDetails: string
}

export type ImportView = { batch: ImportBatch; items: ImportItem[]; absentItems: ImportItem[] }

export type PriceRecord = {
  id: string
  importId: string
  itemId: string
  supplierId: string
  productId: string
  price: number
  previousPrice: number | null
  difference: number | null
  percentage: number | null
  classification: string
  createdAt: string
}

const labels: Record<string, string> = {
  PENDENTE: 'Pendente', PRONTO: 'Pronto para confirmar', PRONTA: 'Pronta para confirmar',
  PARCIAL: 'Parcial, com pendências', CONCLUIDA: 'Concluída', FALHA: 'Falha na extração',
  DUPLICADA: 'Arquivo duplicado', NOVO: 'Novo', AUMENTOU: '↑ Aumentou',
  DIMINUIU: '↓ Diminuiu', SEM_ALTERACAO: '= Sem alteração',
}

export const statusLabel = (status: string) => labels[status] || status
export const formatDate = (date: string) => new Date(date).toLocaleString('pt-BR')
export const formatPercent = (value: number | null) => value === null ? '—' : `${value > 0 ? '+' : ''}${value.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}%`

export function validateDocument(file: { name: string; size: number } | null) {
  if (!file) return 'Selecione um PDF ou uma imagem JPG ou PNG.'
  if (!/\.(pdf|jpe?g|png)$/i.test(file.name)) return 'Selecione um arquivo PDF, JPG, JPEG ou PNG.'
  if (!file.size) return 'O arquivo está vazio.'
  if (file.size > 10 * 1024 * 1024) return 'O arquivo deve ter no máximo 10 MB.'
  return ''
}

export const canConfirm = (item: ImportItem) => !item.confirmed && !item.error && !item.reviewRequired

export const extractionLabel = (method: string) => ({ TEXT: 'Texto do PDF', OCR: 'Reconhecimento de imagem', MIXED: 'Texto e reconhecimento de imagem', NONE: 'Não concluída' })[method] || 'Não informada'

export function summary(items: ImportItem[]) {
  return items.reduce<Record<string, number>>((result, item) => {
    result[item.classification] = (result[item.classification] || 0) + 1
    return result
  }, {})
}
