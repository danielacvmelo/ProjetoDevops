import type { PriceRecord } from '../domain/imports'
import { formatDate, formatPercent, statusLabel } from '../domain/imports'
import { formatMoney } from '../domain/cadastros'

type Props = { records: PriceRecord[]; productName: (id: string) => string; supplierName?: (id: string) => string; presentation?: (record: PriceRecord) => string; onDetails?: (record: PriceRecord) => void; busy?: boolean }

export default function PriceTable({ records, productName, supplierName, presentation, onDetails, busy }: Props) {
  return <div className="table-container"><table className="price-table">
    <thead><tr><th scope="col">Data</th><th scope="col">Produto e apresentação</th>{supplierName && <th scope="col">Fornecedor</th>}<th scope="col">Anterior</th><th scope="col">Atual</th><th scope="col">Diferença</th><th scope="col">Variação</th><th scope="col">Resultado</th></tr></thead>
    <tbody>{records.map(record => <tr key={record.id}><td>{formatDate(record.createdAt)}</td><td>{productName(record.productId)}{presentation && <small>{presentation(record)}</small>}{onDetails && <button type="button" className="text-button" disabled={busy} onClick={() => onDetails(record)} aria-label={`Ver apresentação de ${productName(record.productId)} na importação ${record.importId}`}>Ver apresentação</button>}</td>{supplierName && <td>{supplierName(record.supplierId)}</td>}<td>{record.previousPrice === null ? '—' : formatMoney(record.previousPrice)}</td><td>{formatMoney(record.price)}</td><td>{record.difference === null ? '—' : formatMoney(record.difference)}</td><td>{formatPercent(record.percentage)}</td><td><span className={`status ${record.classification.toLowerCase()}`}>{statusLabel(record.classification)}</span></td></tr>)}</tbody>
  </table>{!records.length && <p className="empty">Nenhum preço confirmado para esta consulta.</p>}</div>
}
