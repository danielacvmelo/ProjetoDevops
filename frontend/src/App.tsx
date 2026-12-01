import { useState } from 'react'
import Products from './pages/Products'
import Suppliers from './pages/Suppliers'
import Imports from './pages/Imports'
import History from './pages/History'
import './App.css'

function App() {
  const [page, setPage] = useState<'products' | 'suppliers' | 'imports' | 'history'>('products')

  return (
    <div className="app">
      <header className="app-header"><div className="brand"><span className="brand-symbol" aria-hidden="true">P</span><div><strong>Preços e estoque</strong><small>Gestão da loja</small></div></div><span className="local-notice">Cadastros e acompanhamento de preços</span></header>
      <div className="app-layout">
        <nav className="app-nav" aria-label="Cadastros">
          <span className="nav-caption">CADASTROS</span>
          <button type="button" aria-current={page === 'products' ? 'page' : undefined} onClick={() => setPage('products')}>Produtos</button>
          <button type="button" aria-current={page === 'suppliers' ? 'page' : undefined} onClick={() => setPage('suppliers')}>Fornecedores</button>
          <span className="nav-caption">COMPRAS</span>
          <button type="button" aria-current={page === 'imports' ? 'page' : undefined} onClick={() => setPage('imports')}>Importar documentos</button>
          <button type="button" aria-current={page === 'history' ? 'page' : undefined} onClick={() => setPage('history')}>Histórico</button>
        </nav>
        <main className="app-content">{page === 'products' ? <Products /> : page === 'suppliers' ? <Suppliers /> : page === 'imports' ? <Imports /> : <History />}</main>
      </div>
    </div>
  )
}

export default App
