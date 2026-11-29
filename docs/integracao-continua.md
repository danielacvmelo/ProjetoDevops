# Integração contínua

O workflow `.github/workflows/ci.yml`, chamado **Build e testes**, verifica o frontend e o backend em jobs independentes no GitHub Actions.

## Quando executa

- Em push para qualquer branch, incluindo branches de funcionalidades, develop e master.
- Em abertura, atualização ou reabertura de Pull Requests destinados a develop ou master.
- Manualmente pela aba Actions, depois que o workflow estiver disponível na branch padrão do repositório.

É normal um push de uma branch com PR aberto gerar duas execuções: uma verifica a branch e outra o resultado de sua integração no destino. Uma execução antiga para a mesma referência pode ser cancelada quando chega um novo commit.

## Verificações

| Job | Ambiente | Comandos |
| --- | --- | --- |
| Frontend | Ubuntu, Node.js 24 e npm | npm ci, npm test e npm run build |
| Backend | Ubuntu, Java 21 Temurin, Maven e Tesseract com português e inglês | mvn --batch-mode --no-transfer-progress clean verify |

As dependências do npm são instaladas com o lockfile versionado. Os dois jobs usam cache de dependências, sem depender de arquivos instalados no computador dos integrantes.

O backend usa o perfil de teste H2 em modo PostgreSQL definido nos testes. Os PDFs originais em docs/exemplos são incluídos pelo checkout e usados pelos testes. Os comandos Maven são executados dentro de backend, preservando os caminhos relativos dos documentos.

Antes do Maven, o job instala Tesseract, os idiomas `por` e `eng` e fontes DejaVu. Os testes de OCR executam o programa real com imagens e páginas escaneadas derivadas dos PDFs originais, incluindo rotação, inclinação e PDF misto. Também verificam a exigência de conferência antes da confirmação.

O workflow não exige credenciais de banco, arquivo .env ou segredos externos. Não faz deploy, commit, push nem criação de branches. O token automático tem somente permissão de leitura do conteúdo do repositório.

## Resultados e arquivos

Na aba Actions, abra **Build e testes**, selecione a execução e confira os jobs **Frontend** e **Backend**. No PR, veja a seção de verificações antes de integrar.

Uma falha na instalação, nos testes ou na compilação reprova a execução. Não há configuração para ignorar falhas. Abra o job e a etapa com erro para localizar a causa e envie a correção em um novo commit da mesma branch.

Os arquivos abaixo ficam disponíveis como artifacts por sete dias:

- frontend-dist: arquivos gerados em frontend/dist, somente após testes e build aprovados.
- backend-jar: JAR executável gerado pelo Maven, somente após verificação aprovada.
- backend-testes: relatórios do Surefire, inclusive quando algum teste falha, desde que os relatórios tenham sido gerados.

Se o backend falhar antes de executar os testes, não haverá relatórios para guardar. Isso não transforma a falha do build em sucesso.

O pipeline mostra falhas, mas impedir um merge exige configurar as verificações como obrigatórias nas regras de proteção da branch ou no ruleset do GitHub. Essa configuração não é alterada por este pacote.

## Reproduzir localmente

Na raiz do repositório, com Node.js 24, Java 21, Maven 3.9 e Tesseract com os idiomas `por` e `eng` instalados:

```powershell
cd frontend
npm ci
npm test
npm run build
cd ../backend
mvn --batch-mode --no-transfer-progress clean verify
cd ..
```

Para executar os testes do backend somente com Docker instalado, veja [Reconhecimento de documentos](ocr-documentos.md).

## Limites desta etapa

O workflow valida testes automatizados e builds. A execução real no GitHub depende de o arquivo ser enviado e de GitHub Actions estar habilitado no repositório. A preparação local do pacote não substitui uma execução verde na aba Actions.

Esta etapa não verifica a interface pelo navegador nem executa a aplicação com PostgreSQL e Docker Compose. Essas verificações permanecem necessárias para a entrega final.

## Referências

- [Checkout](https://github.com/actions/checkout)
- [Configuração do Node.js](https://github.com/actions/setup-node)
- [Configuração do Java](https://github.com/actions/setup-java)
- [Armazenamento de artifacts](https://github.com/actions/upload-artifact)
