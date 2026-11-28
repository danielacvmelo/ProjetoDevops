# PDFs originais fornecidos pelo professor

Os arquivos Fornecedor_1.pdf e Fornecedor_2.pdf foram copiados sem alterações. Os exemplos fictícios anteriores foram retirados do pacote.

## Conteúdo e interpretação

| Arquivo | Produto | Valores nas duas colunas |
| --- | --- | --- |
| Fornecedor_1.pdf | ACUCAR DE COCO | Preço KG: 32; Preço Fardo: 32 |
| Fornecedor_1.pdf | DOCANTE STEVIA COLOR ANDINA 40G | Preço KG: 78; Preço Fardo: 78 |
| Fornecedor_2.pdf | ACUCAR DE COCO | ATACADO: 32; VAREJO: 32 |
| Fornecedor_2.pdf | DOCANTE STEVIA COLOR ANDINA 40G | ATACADO: 78; VAREJO: 78 |

Cada coluna de preço gera um item separado, totalizando quatro itens por arquivo. Isso preserva as duas modalidades de preço em vez de escolher uma silenciosamente.

No primeiro arquivo, as referências 1076 e 1077 e as unidades KG e UN são extraídas. As colunas de preço são preservadas literalmente: o leitor não corrige a aparente divergência entre o cabeçalho Preço KG e a unidade UN do segundo produto.

No segundo arquivo não há referência, unidade ou quantidade. Esses campos não são inferidos pelo nome ou pelo texto 40G. A unidade fica vazia e impede a confirmação até a conferência manual. Quantidade ausente permanece null, permitida pela API.

O campo packaging recebe o nome da coluna comercial, como Preço Fardo ou ATACADO. Ele não informa o tamanho físico do fardo: esse tamanho não está disponível nos documentos. A conferência pode ajustar o campo com base em informações confirmadas pelo usuário.

## Demonstração

Com a API e o banco iniciados, execute na raiz do projeto:

```powershell
.\docs\exemplos\demonstrar.ps1
```

Requer PowerShell e curl.exe. O roteiro cria produtos de demonstração com códigos PROF-1076 e PROF-1077 quando não existem, cria dois fornecedores diferentes, envia os PDFs originais e associa os itens sem inventar unidades.

Resultado esperado:
- Fornecedor 1: quatro preços NOVO, importação CONCLUIDA.
- Fornecedor 2: quatro itens PENDENTE por unidade ausente, sem preços incorporados ao histórico.

O script grava registros no banco configurado. Cada execução cria novos fornecedores. Para outra porta, use o parâmetro -BaseUrl http://localhost:8081/api.

## Comparação temporal

Esses PDFs apresentam dois layouts, com os mesmos preços. Não são evidência de alteração temporal do mesmo fornecedor. Não há aumento, redução ou preço zero nos arquivos originais.

Os casos de aumento, redução, igualdade e preço inválido são verificados nos testes automatizados. Para demonstrar todos esses casos na interface final será necessário receber tabelas posteriores do mesmo fornecedor ou combinar uma simulação explícita com o professor. Os originais não devem ser modificados para parecer documentos reais com outros preços.
