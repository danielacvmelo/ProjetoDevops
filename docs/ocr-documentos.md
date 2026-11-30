# Reconhecimento de documentos

A API Java aceita PDF, JPG e PNG. O Tesseract executa localmente no backend, sem serviço externo ou chave paga. O PDFBox lê o texto existente no PDF e renderiza as páginas que precisarem de OCR. Os bytes originais ficam preservados no banco.

## O que é reconhecido

- PDFs com texto, PDFs escaneados e PDFs mistos com páginas dos dois tipos.
- Imagens JPG e PNG, incluindo documentos fotografados ou capturas de tela legíveis.
- Os dois modelos de tabela fornecidos pelo professor, preservando cada coluna comercial de preço.
- Tabelas com cabeçalhos reconhecíveis de descrição/produto e preço/valor, inclusive em ordens de colunas diferentes, com campos opcionais de código, unidade, quantidade, apresentação e categoria.
- Descrições quebradas em linhas, preços em modalidades distintas e tabelas com grades. A posição dos textos e as divisões visuais são utilizadas para reconstruir linhas e células.

O processamento ajusta escala de cinza, tamanho, margens e pequenas inclinações de até cinco graus. Identifica uma região clara de documento quando possível, normaliza cabeçalhos de fundo escuro e tenta rotações de 90, 180 e 270 graus. Usa modos complementares do OCR e, nas grades detectadas, pode ler cada célula separadamente. Isso ajuda a leitura, mas não garante correção em fotos desfocadas, cortadas, com reflexos, sombras fortes, perspectiva ou compressão excessiva. Não há reconhecimento específico de escrita manual.

Reconhecer letras e números não garante a interpretação de qualquer tabela. Layouts desconhecidos com texto legível ficam como linhas pendentes para correção. Campos ausentes não são inventados. Vínculos anteriores do mesmo fornecedor e apresentação comercial são reaproveitados.

Também são aproveitadas correspondências exatas e inequívocas de nome e unidade com o catálogo. Quando não houver correspondência, os produtos reconhecidos são cadastrados automaticamente, inativos, com as informações disponíveis e observações de origem. Os campos ausentes ficam para preenchimento na tela Produtos. Apresentações diferentes não criam um produto novo para cada preço. A quantidade do fornecedor não movimenta estoque e o preço VAREJO não define automaticamente o preço de venda da loja.

## Conferência

Itens obtidos por OCR ou pela tabela genérica são preenchidos como rascunhos e recebem `reviewRequired=true`. Mesmo com produto já associado e preço preenchido, não entram no histórico enquanto não forem conferidos e salvos pelo PUT existente. Confirme descrição, referência, unidade, modalidade, quantidade e preço no documento original.

Salvar o item representa essa conferência. As validações de preço positivo, campos obrigatórios, produto associado e apresentação repetida continuam sendo aplicadas. A confirmação pode ser parcial; o histórico permanece imutável e não se duplica ao confirmar novamente.

`ocrConfidence` é a média de confiança das palavras na imagem processada, de 0 a 100 quando disponível. Não é uma probabilidade de acerto do preço e não dispensa a conferência.

## Execução

A imagem `backend/Dockerfile` instala Tesseract com português e inglês. Na raiz, com `.env` configurado e Docker em execução:

```powershell
docker compose up --build -d --wait --wait-timeout 180
```

Para executar a API diretamente, instale Tesseract com os idiomas `por` e `eng` e confirme no terminal:

```powershell
tesseract --version
tesseract --list-langs
```

Se o executável não estiver no PATH, configure `OCR_COMMAND` com seu caminho completo. `OCR_TIMEOUT_SECONDS` permite alterar o limite por execução entre 1 e 30 segundos; o padrão é 15. Na execução pelo Compose, o executável e os idiomas já estão disponíveis com os valores padrão. Variáveis definidas no `.env` só chegam ao serviço se estiverem mapeadas no Compose.

## Testar

Com Java 21, Maven 3.9 e Tesseract instalados, execute `mvn clean verify` na pasta `backend`. O GitHub Actions instala o OCR antes dos testes.

Alternativa no PowerShell, na raiz do repositório, usando apenas Docker:

```powershell
docker build -f backend/Dockerfile.tests -t projeto-ocr-testes .
docker run --rm --mount "type=bind,source=$($PWD.Path),target=/workspace" projeto-ocr-testes
```

O segundo comando gera `backend/target`, ignorado pelo Git. Ele usa H2 e não acessa o banco da aplicação. O repositório completo precisa estar montado, pois os testes leem `docs/exemplos`.

Os testes geram em memória imagens PNG/JPG, rotações, inclinação simulada, PDF escaneado e PDF misto a partir de `Fornecedor_1.pdf`. Também cobrem o PDF textual original, tabela genérica, conteúdo incompatível, executável ausente, download original, bloqueio antes da revisão, vínculo automático, confirmação sem duplicação e reenvio após falha. Os PDFs originais não são modificados. Fotos reais de WhatsApp, xerox ou telas ainda precisam ser avaliadas com amostras da loja.

Há ainda amostras de regressão em `backend/src/test/resources/imports`: capturas de tabelas, fotografias de papel, descrições em duas linhas e dois PDFs mais extensos enviados para teste. Os testes não utilizam nomes de fornecedores ou produtos como regras de extração. Há casos de colunas em ordens diferentes e criação automática de cadastros sem duplicação de apresentações.

## Envio pela API

O endpoint continua sendo `POST /api/imports`, multipart com `supplierId` e `file`. A extensão ou o tipo declarado pelo cliente não substitui a identificação pelo conteúdo. Exemplo com um fornecedor já cadastrado:

```powershell
curl.exe -F "supplierId=UUID-DO-FORNECEDOR" -F "file=@C:/caminho/foto.jpg" http://localhost:8080/api/imports
```

Receber HTTP 201 significa que a tentativa foi registrada. Confira `batch.status`, `batch.error`, `batch.extractionMethod` e os erros de cada item. Quando houver falha, consulte `docker compose logs backend`. Depois de corrigir a causa, é possível reenviar o mesmo arquivo. Uma importação anterior bem-sucedida do mesmo arquivo e fornecedor será identificada como duplicada.

A tela **Importar documentos** aceita PDF, JPG, JPEG e PNG de até 10 MB. Depois do envio, informa o tipo de leitura e as pendências. Use **Visualizar documento original** para comparar o PDF ou a imagem com os dados extraídos. Clique em **Conferir** em cada item lido por OCR, revise os campos e use **Salvar conferência**. Depois confirme os itens válidos. O histórico também permite visualizar e baixar o arquivo original.

A interface aguarda até dois minutos pelo envio; o Nginx está configurado para aguardar até 130 segundos pela API. Se houver timeout, atualize a lista antes de tentar novamente. Veja [Testes finais](testes-finais.md) para verificar o fluxo completo.

Se uma tentativa anterior ainda não tiver preços confirmados, use **Extrair novamente** para aplicar uma correção do leitor ao mesmo arquivo. Essa operação substitui os itens e as correções da tentativa, mediante confirmação, sem modificar os bytes recebidos. Quando há preços confirmados, o reprocessamento é bloqueado para proteger o histórico.

## Limites

- 10 MB por arquivo e 11 MB por requisição multipart.
- Até 100 páginas de PDF, das quais no máximo 10 podem precisar de OCR.
- Até 24 megapixels por imagem enviada e 2000 itens por documento.
- Orçamento de 45 segundos para OCR por documento, com execução individual limitada a 15 segundos por padrão. Preparação, fila e demais operações podem acrescentar tempo.
- Um processo de OCR por instância da API; espera na fila de até cinco segundos. Quando ocupado ou acima dos limites, a tentativa falha de forma explícita.

Documentos longos devem ser divididos. Uma falha de processamento da extração impede a incorporação daquele documento; uma extração concluída com itens incompletos permite a correção e confirmação parcial.

## Referências

- [Tesseract: linha de comando e TSV](https://tesseract-ocr.github.io/tessdoc/Command-Line-Usage.html)
- [Tesseract: qualidade das imagens](https://tesseract-ocr.github.io/tessdoc/ImproveQuality.html)
- [Apache PDFBox 3](https://pdfbox.apache.org/3.0/migration.html)
