# Executar o sistema com Docker Compose

## Requisito

Docker Desktop com suporte a containers Linux e Docker Compose, instalado e em execução. No Linux, Docker Engine com o plugin Compose também atende. Confira:

```powershell
docker version
docker compose version
```

Java, Maven e Node.js são usados dentro das imagens; não precisam estar instalados no computador para executar o sistema desta forma. A primeira execução precisa de internet para baixar imagens e dependências.

## Configurar e iniciar

Na raiz do repositório, se ainda não existir `.env`:

```powershell
Copy-Item .env.example .env
```

Abra o `.env` e troque o valor de `DB_PASSWORD` por uma senha local. Não versione esse arquivo. Depois:

```powershell
docker compose config --quiet
docker compose up --build -d --wait --wait-timeout 180
docker compose ps
```

Acesse **http://localhost:8088**.

| Serviço | Função | Endereço padrão no computador |
| --- | --- | --- |
| frontend | Nginx, arquivos React e encaminhamento de /api | http://localhost:8088 |
| backend | API Java/Spring Boot | http://localhost:8080/api |
| db | PostgreSQL com volume persistente | localhost:5432 |

As portas são publicadas somente em `127.0.0.1`, para uso no próprio computador. Os containers se comunicam pela rede interna do Compose. O navegador acessa apenas a origem do frontend.

`FRONTEND_PORT`, `SERVER_PORT` e `DB_PORT` alteram as portas no computador, sem alterar as portas internas. `CORS_ORIGINS` continua disponível para o frontend em desenvolvimento pelo Vite ou outros clientes em origens diferentes.

## Verificar o fluxo

1. Confira `docker compose ps`: o banco e o frontend devem ficar healthy. O healthcheck do frontend faz uma consulta à API pelo Nginx, que acessa o banco. O backend aparece como running.
2. Abra a página, cadastre produtos e fornecedores e recarregue para conferir a persistência.
3. Em Importar documentos, envie um dos originais em `docs/exemplos` ou uma imagem JPG/PNG legível da tabela. Visualize o original, confira os itens, faça as associações e confirme apenas os válidos. Os itens lidos por OCR exigem conferência individual.
4. No segundo layout, a unidade precisa de conferência manual. Não a deduza automaticamente do nome do produto.
5. Consulte Histórico e os resultados da importação.
6. Para conferir persistência após reinicialização, execute os comandos de parar e iniciar abaixo e consulte novamente os cadastros e o histórico.

Consulta rápida pela mesma origem usada pelo frontend:

```powershell
Invoke-RestMethod http://localhost:8088/api/products
```

O roteiro `docs/exemplos/demonstrar.ps1` também pode ser executado com `-BaseUrl http://localhost:8088/api`, passando pelo Nginx.

## Logs

```powershell
docker compose logs -f backend
docker compose logs -f frontend
docker compose logs -f db
```

No backend, os logs de importação mostram o identificador, a extração, pendências, falhas e confirmação. O frontend registra as requisições recebidas pelo Nginx.

## Parar e iniciar novamente

```powershell
docker compose down
docker compose up -d --wait --wait-timeout 180
```

O volume `postgres_data` preserva os cadastros, documentos recebidos e históricos. Não use a opção `-v` se quiser manter esses dados.

Após alterar o código, reconstrua as imagens:

```powershell
docker compose up --build -d --wait --wait-timeout 180
```

## Problemas comuns

- Docker não reconhecido ou sem conexão: confira a instalação e se o Docker Desktop está iniciado, usando containers Linux.
- Porta ocupada: altere a variável da porta no `.env` e execute o Compose novamente.
- Erro de senha: confira `DB_USER`, `DB_NAME` e `DB_PASSWORD`. Alterar essas variáveis depois de criar o volume não altera automaticamente usuários e senhas do PostgreSQL existente.
- Frontend unhealthy ou erro 502: confira os logs do backend e do banco. A página pode estar disponível antes de a API terminar de iniciar.
- Arquivo grande: o limite é 10 MB por arquivo. O Nginx aceita a sobrecarga multipart, mantendo o limite do backend.
- Falha ao baixar imagens ou dependências: confira a conexão e execute o build novamente.

Os dois PDFs originais validam layouts diferentes e têm preços iguais. Eles não demonstram sozinhos todos os casos de variação temporal exigidos na apresentação.

Para verificar os cadastros, importações, OCR, pendências, histórico e persistência numa única rodada, siga [Testes finais](testes-finais.md).
