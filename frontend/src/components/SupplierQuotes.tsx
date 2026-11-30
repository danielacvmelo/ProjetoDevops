import { formatMoney } from '../domain/cadastros'
import { formatDate } from '../domain/imports'
import { compareSupplierQuotes, type SupplierQuote } from '../domain/supplierQuotes'
import { useApiList } from '../hooks/useApiList'

type Props = { productId: string; supplierName: (id: string) => string }

export default function SupplierQuotes({ productId, supplierName }: Props) {
  const quotes = useApiList<SupplierQuote>(`/imports/supplier-quotes?productId=${encodeURIComponent(productId)}`)
  const groups = compareSupplierQuotes(quotes.items)

  return <section className="panel editor" aria-label="Melhor preço entre fornecedores" aria-busy={quotes.loading}>
    <h2>Melhor preço entre fornecedores</h2>
    {quotes.loading ? <p role="status">Consultando cotações...</p> : quotes.error ? <p className="error" role="alert">{quotes.error}</p> :
      groups.length === 0 ? <p>Este produto ainda não tem preços confirmados.</p> : <>
        <p className="help">Último preço confirmado de cada fornecedor por apresentação. A data é a da importação.</p>
        {groups.map(({ key, presentation, rows, bestPrice, missingPackageQuantity }) => <section key={key}>
          <h3>{presentation.packaging} · {presentation.unit}{presentation.quantity !== null && ` · Quantidade: ${presentation.quantity.toLocaleString('pt-BR')}`}</h3>
          {missingPackageQuantity && <p className="help">Compare a quantidade das embalagens antes de escolher um fornecedor.</p>}
          <div className="table-container"><table aria-label={`Cotações de ${presentation.packaging} em ${presentation.unit}`}>
            <thead><tr><th scope="col">Fornecedor</th><th scope="col">Preço</th><th scope="col">Data da importação</th><th scope="col">Comparação</th></tr></thead>
            <tbody>{rows.map(({ quote, conflicting }) => <tr key={quote.id}>
              <td>{supplierName(quote.supplierId)}</td>
              <td>{conflicting ? '—' : formatMoney(quote.price)}</td>
              <td>{formatDate(quote.importedAt)}</td>
              <td>{conflicting ? 'Preços divergentes na mesma importação' : quote.price === bestPrice ? <span className="status">Menor preço</span> : '—'}</td>
            </tr>)}</tbody>
          </table></div>
        </section>)}
      </>}
  </section>
}
