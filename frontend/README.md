# Frontend

Interface do Sistema de Monitoramento de Preços, Estoque e Compras, desenvolvida com React, TypeScript e Vite.

## Requisitos

- Node.js 24 LTS com npm.

## Executar localmente

Inicie a API e o PostgreSQL seguindo [backend/README.md](../backend/README.md). O frontend precisa da API para consultar e salvar registros.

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

A tela **Importar PDF** permite escolher fornecedor, enviar um arquivo de até 10 MB, conferir a extração, corrigir campos e associar cada item a um produto interno. Salvar a conferência não confirma preços: use **Confirmar itens válidos** após revisar os dados. Itens incompletos permanecem pendentes, e preços já confirmados não podem ser editados.

A lista de importações permite reabrir o processamento após sair da tela ou recarregar a página, consultar falhas, abrir a tentativa original de um arquivo duplicado e baixar o PDF recebido.

Os resultados mostram preço anterior, atual, diferença em reais, variação percentual e classificação textual. A tela **Histórico** permite filtrar por produto, fornecedor e importação e consultar a apresentação comercial original de cada registro.

Os PDFs do professor estão em `docs/exemplos`. O segundo formato não informa unidade: preencha esse campo somente após conferir a apresentação. Cada coluna de preço é um item independente; não confunda atacado, varejo, KG e fardo. Os dois originais têm preços iguais e não comprovam variação temporal por si só.

O envio pode levar até 60 segundos. Se ocorrer falha ou timeout, consulte e atualize a lista antes de repetir a operação. A API registra tentativas duplicadas e impede duplicação silenciosa do histórico.

Os testes do frontend incluem validação do arquivo, envio multipart, correção de campos, confirmação, tratamento de erros e apresentação dos resultados.
