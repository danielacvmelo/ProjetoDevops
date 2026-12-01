export type SupplierQuote = {
  id: string
  supplierId: string
  importId: string
  importedAt: string
  unit: string
  packaging: string
  quantity: number | null
  price: number
}

const normalize = (value: string) => value.normalize('NFD').replace(/\p{M}/gu, '').trim().toLowerCase().replace(/\s+/g, ' ')
const bulkPackaging = /\b(fardo|caixa|pacote|kit|cx|fd|pct)s?\b/

export function compareSupplierQuotes(latestFirst: SupplierQuote[]) {
  const presentations = new Map<string, {
    presentation: SupplierQuote
    suppliers: Map<string, { quote: SupplierQuote; conflicting: boolean }>
  }>()

  for (const quote of latestFirst) {
    const key = JSON.stringify([normalize(quote.unit), normalize(quote.packaging), quote.quantity])
    let group = presentations.get(key)
    if (!group) {
      group = { presentation: quote, suppliers: new Map() }
      presentations.set(key, group)
    }
    const latest = group.suppliers.get(quote.supplierId)
    if (!latest) group.suppliers.set(quote.supplierId, { quote, conflicting: false })
    else if (latest.quote.importId === quote.importId && latest.quote.price !== quote.price) latest.conflicting = true
  }

  return Array.from(presentations, ([key, { presentation, suppliers }]) => {
    const rows = Array.from(suppliers.values()).sort((a, b) => a.quote.price - b.quote.price)
    const comparable = rows.filter(row => !row.conflicting)
    const missingPackageQuantity = presentation.quantity === null &&
      bulkPackaging.test(normalize(`${presentation.unit} ${presentation.packaging}`))
    const bestPrice = comparable.length >= 2 && !missingPackageQuantity ? comparable[0].quote.price : null
    return { key, presentation, rows, bestPrice, missingPackageQuantity }
  })
}
