# Frontend

Interface do Sistema de Monitoramento de Preços, Estoque e Compras, desenvolvida com React, TypeScript e Vite.

## Requisitos

- Docker Desktop com Docker Compose para executar tudo em containers.
- Node.js 24 LTS com npm apenas para desenvolvimento ou testes fora dos containers.

## Executar com Docker

Na raiz do repositório, copie `.env.example` para `.env` se ainda não existir e defina `DB_PASSWORD` com uma senha local. Depois:

```powershell
docker compose up --build -d --wait --wait-timeout 180
```

Acesse **http://localhost:8088**. O frontend é compilado com Node.js 24 e servido pelo Nginx. Não é necessário executar npm no computador para usar esta opção.

O navegador envia as requisições para `/api` no mesmo endereço. O Nginx as encaminha ao serviço `backend:8080` dentro da rede do Compose, preservando o caminho e o cabeçalho Host. Assim, a interface usa uma única origem para páginas e API.

O healthcheck do frontend consulta `/api/products` pelo Nginx, verificando também a comunicação com o backend e o banco. A primeira inicialização pode demorar enquanto as imagens são baixadas e compiladas.

Para mudar a porta da página, altere `FRONTEND_PORT` no `.env`, por exemplo para `8090`, e execute novamente o Compose. Não precisa alterar o código da API nem o CORS para acessar a interface pelo Nginx. `SERVER_PORT` controla somente a porta publicada da API; entre containers ela continua em `8080`.

O build Docker ignora os arquivos `.env*` locais do frontend e usa `/api` como endereço da API. Configurações locais do Vite não são incluídas na imagem.

O limite de envio no Nginx é 12 MB por requisição; a API mantém 10 MB por arquivo e 11 MB por requisição. Arquivos acima do limite são rejeitados. A interface aguarda até 120 segundos pelo envio e o Nginx até 130 segundos pela resposta da API.

Instruções de logs, persistência e verificação do ambiente: [docs/execucao-docker.md](../docs/execucao-docker.md).

## Executar localmente

Inicie a API e o PostgreSQL seguindo [backend/README.md](../backend/README.md). O frontend precisa da API para consultar e salvar registros.

Se quiser executar apenas API e banco com Docker para desenvolver a interface pelo Vite, use `docker compose up --build -d db backend` na raiz.

A partir da raiz do repositório:

```sh
cd frontend
npm ci
npm run dev
```

Acesse o endereço informado pelo Vite no terminal (normalmente http://localhost:5173).

O Vite encaminha `/api` para `http://localhost:8080`. Não é necessário configurar variáveis para usar essas portas.

Para usar outro endereço, copie `frontend/.env.example` para `frontend/.env.local` e ajuste `API_PROXY_TARGET`. Reinicie o Vite depois de alterar as variáveis. `VITE_API_URL` define o endereço público da API no frontend; o padrão é `/api`.

Em uma publicação, configure o servidor para encaminhar `/api` ao backend ou defina `VITE_API_URL` com a URL completa antes do build. Para uma API em outra origem, ajuste também `CORS_ORIGINS` no backend. Variáveis `VITE_` ficam visíveis no navegador e não devem conter segredos.

## Verificar o projeto

```sh
npm run build
npm test
npm run lint
```

O build verifica o TypeScript e gera os arquivos de produção em `dist/`.

## Estrutura

- `src/main.tsx`: inicialização do React.
- `src/App.tsx`: estrutura da aplicação e navegação dos cadastros.
- `src/pages/`: telas de produtos e fornecedores.
- `src/components/`: campo reutilizável dos formulários.
- `src/domain/`: tipos e validações dos cadastros.
- `src/hooks/`: consulta e gravação dos registros pela API.
- `src/services/`: cliente HTTP e tratamento das respostas do backend.
- `tests/`: testes de cadastros, cliente HTTP e importação.
- `src/index.css`: estilos globais.
- `src/App.css`: estilos das telas.
- `vite.config.ts`: configuração do Vite.

## Cadastros disponíveis

- Produtos: cadastro, busca por nome, código ou categoria e edição.
- Fornecedores: cadastro, busca por nome e consulta dos dados de contato.
- Validação de campos obrigatórios, preços e estoques não negativos, códigos de produtos e nomes de fornecedores duplicados.
- Carregamento dos dados, confirmação de gravação e mensagens de erro com opção de tentar novamente.
- Testes das regras de validação, normalização da busca e tratamento das respostas HTTP com o executor nativo do Node.js.

Os cadastros são consultados e salvos pela API. Os identificadores são gerados pelo backend. Na execução normal, o backend persiste os registros no PostgreSQL.

Os dados antigos do armazenamento local não são lidos, apagados nem migrados automaticamente. Caso tenha cadastrado dados antes desta integração, cadastre-os novamente com a API em execução.

Se o backend estiver indisponível, o sistema exibirá um erro e não usará armazenamento local como alternativa. Se uma gravação falhar, o formulário permanece preenchido para nova tentativa.

## Importação e histórico

A tela **Importar documentos** permite escolher fornecedor e enviar PDF, JPG, JPEG ou PNG de até 10 MB. A API lê o texto dos PDFs e aplica OCR quando necessário, inclusive em documentos escaneados e fotos. Campos ausentes ou não reconhecidos permanecem pendentes.

Produtos reconhecidos são localizados ou cadastrados automaticamente. Novos cadastros ficam inativos, disponíveis em **Produtos → Conferir cadastro**, com o máximo de informações identificado e observações que preservam referências, apresentações, quantidades e preços de origem. Complete os campos ausentes antes de ativar o produto. Estoque zerado é um valor inicial de cadastro, sem movimentação causada pela tabela do fornecedor.

Use **Visualizar documento original** para abrir o PDF ou a imagem na própria tela e comparar com os campos preenchidos. O download do original também está disponível. O texto extraído pode conter erros e não substitui a conferência da imagem.

Itens lidos por OCR ou por uma tabela genérica precisam ser conferidos e salvos individualmente, mesmo com produto já associado. Salvar a conferência não confirma preços: use **Confirmar itens válidos** após revisar os dados. Itens incompletos permanecem pendentes, e preços já confirmados não podem ser editados.

A lista de importações permite reabrir o processamento após sair da tela ou recarregar a página, consultar falhas, abrir a tentativa original de um arquivo duplicado e baixar o arquivo recebido.

**Extrair novamente** permite aplicar uma versão corrigida do leitor a uma tentativa sem preços confirmados. A interface confirma a substituição dos itens e das correções ainda não confirmadas. O arquivo original é preservado e o catálogo é recarregado. Importações com preços confirmados não permitem essa operação.

Os resultados mostram preço anterior, atual, diferença em reais, variação percentual e classificação textual. A tela **Histórico** permite filtrar por produto, fornecedor e importação, consultar a apresentação comercial de cada registro e visualizar ou baixar seu documento original.

Os PDFs do professor estão em `docs/exemplos`. O segundo formato não informa unidade: preencha esse campo somente após conferir a apresentação. Cada coluna de preço é um item independente; não confunda atacado, varejo, KG e fardo. Os dois originais têm preços iguais e não comprovam variação temporal por si só.

O envio pode levar até dois minutos. Se ocorrer falha ou timeout, consulte e atualize a lista antes de repetir a operação. A API registra tentativas duplicadas e impede duplicação silenciosa do histórico.

Os testes do frontend incluem validação dos formatos e do tamanho, envio multipart sem alterar os bytes, bloqueio de confirmação antes da conferência do OCR, correção de campos, confirmação, tratamento de erros e apresentação dos resultados. O roteiro completo de verificação no navegador está em [Testes finais](../docs/testes-finais.md).
