import { useEffect, useState } from 'react'
import type { ImportBatch } from '../domain/imports'
import { baseUrl } from '../services/api'

export default function DocumentPreview({ batch }: { batch: ImportBatch }) {
  const [visible, setVisible] = useState(false)
  const [url, setUrl] = useState('')
  const [error, setError] = useState('')
  const source = `${baseUrl}/imports/${batch.id}/file`
  const image = batch.mediaType === 'image/jpeg' || batch.mediaType === 'image/png'

  useEffect(() => {
    if (!visible) return
    const controller = new AbortController()
    let objectUrl = ''
    async function load() {
      try {
        const response = await fetch(source, { signal: AbortSignal.any([controller.signal, AbortSignal.timeout(15000)]) })
        if (!response.ok) throw new Error()
        const blob = await response.blob()
        if (controller.signal.aborted) return
        objectUrl = URL.createObjectURL(blob)
        setUrl(objectUrl)
      } catch {
        if (!controller.signal.aborted) setError('Não foi possível abrir a visualização. Tente novamente ou baixe o arquivo original.')
      }
    }
    void load()
    return () => {
      controller.abort()
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [visible, source])

  function toggle() {
    setUrl('')
    setError('')
    setVisible(current => !current)
  }

  return <div className="document-original">
    <div className="document-actions">
      <a href={source} target="_blank" rel="noreferrer">Baixar arquivo original</a>
      {(image || batch.mediaType === 'application/pdf') && <button type="button" onClick={toggle} aria-expanded={visible}>{visible ? 'Ocultar documento' : 'Visualizar documento original'}</button>}
    </div>
    {visible && <div className="document-preview">
      {error ? <p className="error" role="alert">{error}</p> : !url ? <p role="status">Carregando documento...</p> : image ? <img src={url} alt={`Documento original: ${batch.fileName}`} onError={() => setError('Não foi possível exibir esta imagem. Baixe o arquivo original para conferir.')} /> : <iframe src={url} title={`Documento original: ${batch.fileName}`} />}
    </div>}
  </div>
}
