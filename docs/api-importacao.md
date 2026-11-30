# API de importação de documentos

A API usa Java/Spring Boot e PostgreSQL. A migração V2 adiciona importações, itens, vínculos e histórico. A V3 acrescenta os metadados de OCR. A V4 acrescenta cadastro automático, categoria, informações de origem e um bloqueio transacional para evitar criação concorrente de produtos duplicados. As migrações anteriores são preservadas.

## Formatos suportados

O leitor reconhece os cabeçalhos dos dois PDFs originais do professor:
- Ref. Interna / Produto / Unidade / Preço KG / Preço Fardo.
- Descrição / ATACADO / VAREJO.

Cada linha de produto gera dois itens, um por coluna de preço. A coluna comercial é preservada em packaging, sem inferir o tamanho físico da embalagem. A linha original é guardada em rawLine para conferência.

Unidades e referências ausentes ficam vazias. Quantidade não informada permanece null. Um item sem unidade deve ser corrigido manualmente antes da confirmação. Em especial, 40G no nome não é usado para inventar uma unidade ou quantidade.

A API aceita PDF, JPG e PNG, identificados pelos bytes do arquivo. PDFs com texto fornecem também as posições dos caracteres. Páginas sem tabela textual reconhecida passam pelo Tesseract local. PDFs mistos são processados página a página. A leitura identifica cabeçalhos e posições de colunas, incluindo descrição/produto, referência/código, unidade, quantidade, apresentação, categoria e preços. A ordem pode variar. Tabelas com grades têm recuperação adicional por células. Essa interpretação exige conferência e não representa suporte universal a qualquer documento.

Outros layouts com texto legível permanecem como linhas pendentes, sem inventar preços ou unidades. Arquivos ilegíveis, incompatíveis, protegidos ou acima dos limites geram FALHA. O antigo formato fictício com ponto e vírgula não tem interpretação específica. Não há suporte universal a tabelas. Veja [Reconhecimento de documentos](ocr-documentos.md).

Veja [exemplos/README.md](exemplos/README.md) para o conteúdo dos originais e o roteiro de demonstração.

## Endpoints

| Método | Caminho | Uso |
| --- | --- | --- |
| POST | /api/imports | Multipart: supplierId e file |
| GET | /api/imports | Listar tentativas; filtro opcional supplierId |
| GET | /api/imports/{id} | Pré-visualização, itens, erros e resultados |
| GET | /api/imports/{id}/file | Baixar os bytes originais do arquivo |
| PUT | /api/imports/{id}/items/{itemId} | Corrigir e associar um item |
| POST | /api/imports/{id}/confirm | Incorporar somente os preços válidos |
| POST | /api/imports/{id}/reprocess | Extrair novamente uma tentativa sem preços confirmados |
| GET | /api/imports/history | Histórico; filtros productId, supplierId e importId |
| GET | /api/imports/supplier-quotes | Preços confirmados do produto indicado em productId, com unidade, apresentação, quantidade, fornecedor e data da importação |

POST de arquivo retorna 201 e Location. Confira batch.status: recebimento não significa extração bem-sucedida. PDFs inválidos ou protegidos geram uma tentativa com FALHA; duplicados geram DUPLICADA e duplicateOf, sem novos itens ou preços. Fornecedor inexistente retorna 404.

O detalhe contém batch, com os metadados, e items, com os itens extraídos. O binário não aparece no JSON. A quantidade de itens está em batch.itemCount. Os identificadores são UUID.

`batch.mediaType` informa o tipo detectado; `batch.extractionMethod` pode ser `TEXT`, `OCR`, `MIXED` ou `NONE`. `batch.extractionWarning` contém orientações. Cada item inclui `reviewRequired`, `ocrConfidence` e `extractionWarning`. A confiança é uma média do reconhecimento das palavras da imagem, sem garantia sobre a correção das colunas ou dos preços. O download usa o tipo detectado e uma extensão correspondente.

Os itens também incluem `category`, `sourceDetails` e `productCreated`. O último indica que aquela linha originou um novo cadastro. Modalidades diferentes podem apontar para o mesmo produto, mantendo preços e histórico separados. A interface recarrega o catálogo depois da extração.

## Cadastro automático

O sistema procura vínculos existentes e correspondências exatas de nome e unidade normalizados. Uma unidade ausente pode aproveitar um único produto com o mesmo nome, sem preencher a unidade do documento por suposição. Correspondências ambíguas continuam pendentes de escolha manual.

Sem correspondência, um item com identificação e campos reconhecidos suficientes origina um produto inativo para conferência. A referência é aproveitada como código quando estiver disponível; colisões de códigos recebem um identificador interno, preservando a referência original nas observações. A identidade da importação evita repetir cadastros nas reextrações e nas diferentes apresentações do mesmo produto.

Nome, unidade, categoria, referência, quantidades, apresentações, preços e outros dados reconhecidos são aproveitados nos campos disponíveis e nas observações do produto. O nome completo permanece nas informações de origem quando exceder o limite de 160 caracteres do catálogo. Campos de preço ausentes ficam zerados no cadastro e identificados nas observações; o preço do item continua ausente e pendente.

O preço de venda de um produto novo só é preenchido quando a coluna o identifica explicitamente como preço de venda ou sugerido. VAREJO do fornecedor é preservado como modalidade de origem e não é interpretado automaticamente como preço de venda da loja. O estoque da loja não é inferido da quantidade de uma embalagem ou da disponibilidade de um fornecedor. Cadastros existentes não têm seus preços ou estoques sobrescritos.

Duplicidade é calculada pelos bytes e pelo fornecedor. Uma tentativa anterior com FALHA permite reenviar o mesmo arquivo, por exemplo após corrigir a instalação do OCR. Fotos e PDFs diferentes do mesmo documento não são considerados arquivos idênticos.

## Correção e associação

Envie todos os campos editáveis, por exemplo para um item do primeiro fornecedor:

```json
{
  "reference": "1076",
  "description": "ACUCAR DE COCO",
  "unit": "KG",
  "packaging": "Preço KG",
  "quantity": null,
  "price": 32.00,
  "productId": "UUID-DO-PRODUTO-INTERNO"
}
```

productId pode ser null para manter a associação pendente. Quantidade null é aceita; quantidade informada deve ser positiva. Preço ausente, zero ou negativo, identificação comercial incompleta e apresentações repetidas ficam pendentes.

Preços aceitam duas casas decimais e quantidades três. Referência aceita 80 caracteres, descrição 300, unidade 30 e embalagem/modalidade 100.

`category` é opcional no PUT, com até 100 caracteres. Quando não houver produto selecionado, o salvamento pode localizar ou criar o cadastro a partir dos dados corrigidos. Salvar a conferência mantém as validações; campos obrigatórios ausentes continuam pendentes.

Itens lidos por OCR ou pela tabela genérica começam com `reviewRequired=true`. O PUT representa a conferência explícita e limpa esse bloqueio; o cliente deve enviar todos os campos após a revisão. Um vínculo de produto reutilizado automaticamente não dispensa essa conferência. O POST de confirmação continua ignorando itens com erros.

O vínculo confirmado manualmente é reutilizado apenas para mesmo fornecedor, referência, descrição, unidade e modalidade normalizados. Descrição divergente exige nova associação. Quando a unidade não consta do PDF original e foi completada pelo usuário, uma importação futura volta a exigir a confirmação da unidade; ela não é inferida automaticamente.

## Confirmação e histórico

Os itens válidos geram registros históricos e tornam-se imutáveis. Os pendentes continuam editáveis. Confirmar novamente incorpora apenas pendências corrigidas, sem duplicar preços já confirmados.

Cada novo preço é comparado com o último válido do mesmo fornecedor e apresentação comercial. A comparação usa o produto interno associado, a unidade, a modalidade/embalagem e a quantidade informada. Após a conferência, mudar a referência ou descrição do fornecedor preserva a continuidade do preço. Quando várias linhas compartilham a mesma apresentação, a identificação de origem distingue as linhas. Ao concluir a importação, o sistema guarda a tabela concluída anterior do fornecedor como referência. O detalhe da importação apresenta em `absentItems` as linhas dessa tabela que deixaram de aparecer. Uma ausência não gera preço nem descontinua o produto. Se ele voltar, a comparação usa o último valor válido anterior. Primeira ocorrência é NOVO, sem percentual. Preço de venda e estoque dos produtos não são alterados.

O histórico usa a ordem de confirmação, sem reordenação automática por data comercial do PDF.

Classificações: PENDENTE, PRONTO, NOVO, AUMENTOU, DIMINUIU e SEM_ALTERACAO. PRONTO significa elegível; a comparação definitiva ocorre ao confirmar.

Estados da importação: PENDENTE, PRONTA, PARCIAL, CONCLUIDA, FALHA e DUPLICADA. PARCIAL significa que houve preços confirmados mas restam itens pendentes.

## Limites e operação

Até 10 MB por arquivo, 11 MB por requisição, 100 páginas de PDF, das quais no máximo 10 podem precisar de OCR, 24 megapixels por imagem e 2000 itens por documento. O processamento de OCR tem orçamento de 45 segundos por documento e até 15 segundos por execução por padrão. O limite de multipart ocorre antes do controller e não cria tentativa persistida.

A confirmação é transacional, com restrição de histórico único por item. As operações do mesmo fornecedor usam bloqueio transacional para manter a comparação consistente.

Logs registram início, extração, duplicidade, falha e confirmação pelo identificador. Use docker compose logs -f backend.

Os bytes originais ficam no banco, inclusive nas tentativas duplicadas. Não há exclusão de importações nesta etapa.

Reprocessar preserva os bytes originais e recria os itens de uma tentativa sem preços confirmados, substituindo suas correções ainda não confirmadas. A interface pede confirmação dessa substituição. Tentativas duplicadas e importações com qualquer preço já confirmado retornam 409, preservando o histórico. O cadastro automático reaproveita os produtos reconhecidos na nova extração.

## Testar

Na pasta backend, execute mvn verify com Tesseract, português e inglês instalados. Os testes leem os PDFs originais de docs/exemplos e usam H2 em modo PostgreSQL, com as mesmas migrações SQL. As amostras de imagem e de PDF escaneado são derivadas dos originais em memória. Há alternativa de testes com Docker em [Reconhecimento de documentos](ocr-documentos.md). Confira também PostgreSQL e Docker Compose no ambiente de entrega.

A interface React oferece envio de PDF, JPG, JPEG e PNG em **Importar documentos**, incluindo PDFs escaneados. Permite visualizar o original, conferir e associar os itens e confirmar os válidos. A tela Histórico permite consultar os preços confirmados e visualizar ou baixar o documento de origem. Veja [frontend/README.md](../frontend/README.md).

A extração usa Apache PDFBox: https://pdfbox.apache.org/3.0/migration.html
