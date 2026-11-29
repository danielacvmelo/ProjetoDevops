# Testes finais no navegador

Execute esta rodada depois de concluir as alterações e recompilar o Docker. Use um fornecedor exclusivo de teste para identificar os registros criados. As importações e os históricos não têm exclusão pela interface.

## Preparação

Na raiz do projeto, com Docker em execução e `.env` configurado:

```powershell
docker compose up --build -d --wait --wait-timeout 180
docker compose ps
```

Abra http://localhost:8088 e pressione Ctrl + F5. O menu deve mostrar **Importar documentos**.

Separe os dois PDFs originais de `docs/exemplos` e imagens legíveis das mesmas tabelas em JPG e PNG. Para testar PDF escaneado, use um arquivo composto apenas de imagens, sem camada de texto. Fotografias reais de WhatsApp, xerox e tela devem ser avaliadas separadamente; uma captura nítida do PDF não reproduz todos esses problemas.

## Cadastros e leitura textual

1. Cadastre um fornecedor chamado `Teste final` e os produtos `ACUCAR DE COCO` e `DOCANTE STEVIA COLOR ANDINA 40G`, com unidades verificadas. Recarregue a página: os cadastros devem permanecer.
2. Em **Importar documentos**, selecione esse fornecedor e envie `Fornecedor_1.pdf`. A leitura deve ser **Texto do PDF**, com quatro itens: dois de 32 e dois de 78, em modalidades separadas.
3. Clique em **Visualizar documento original**. Confira o PDF e use o download para verificar que o original continua disponível.
4. Associe cada item ao produto correto e confirme apenas os válidos. O histórico deve mostrar quatro preços novos. Confirmados não devem oferecer edição.
5. Envie o mesmo arquivo novamente para o mesmo fornecedor. Deve aparecer **Arquivo duplicado**, com opção de abrir a importação original, sem aumentar o histórico.

## Imagens e OCR

1. Envie uma imagem JPG ou JPEG da primeira tabela. A leitura deve ser **Reconhecimento de imagem**. Com uma imagem nítida, confira se os quatro preços foram extraídos corretamente.
2. Visualize a foto na própria página. Os itens precisam de conferência, inclusive quando um vínculo anterior já associar o produto. Nenhum item de OCR deve entrar no histórico antes dessa revisão.
3. Clique em **Conferir** no primeiro item. Compare todos os campos com a imagem e salve. Confirme esse único item válido: a importação deve ficar parcial, com os demais pendentes.
4. Confira os demais e conclua. Para os mesmos dados e modalidades, os resultados devem indicar **Sem alteração** em relação ao PDF anterior.
5. Repita com PNG e com PDF escaneado. No escaneado, a leitura também deve usar reconhecimento de imagem. Visualização e download devem funcionar em todos os formatos.
6. Avalie uma foto girada e uma levemente inclinada. Confira os dados; o reconhecimento pode exigir correção em imagens de baixa qualidade.
7. Envie `Fornecedor_2.pdf`: unidade e referência ausentes não devem ser inventadas. Complete a unidade somente depois de verificar o documento e preserve as modalidades ATACADO e VAREJO.

## Pendências e comparação de preços

1. Numa nova importação de teste, salve um item com preço zero. Ele deve continuar pendente e fora do histórico. Repita deixando o produto interno sem associação.
2. Corrija os campos e salve novamente. Somente depois confirme: o registro deve aparecer uma única vez.
3. Para demonstrar variações, use outra imagem do mesmo documento em novas tentativas, mantendo fornecedor, referência, descrição, unidade e modalidade. Na conferência, simule um preço maior em um item e um menor em outro, sem alterar os originais do professor. Deixe os demais iguais.
4. Após confirmar, confira **Aumentou**, **Diminuiu** e **Sem alteração**, além de preço anterior, atual, diferença e percentual. Esses valores simulados servem somente para a demonstração.
5. Em **Histórico**, filtre por produto, fornecedor e importação. Abra a apresentação de um registro e visualize seu documento original. Os preços anteriores devem continuar presentes e imutáveis.

## Erros e persistência

1. Tente selecionar um formato incompatível, um arquivo vazio e um arquivo acima de 10 MB. A interface deve impedir o envio e explicar o problema.
2. Envie uma imagem sem tabela de preços legível. A tentativa deve falhar ou apresentar linhas pendentes para correção; não deve registrar preços inventados.
3. Recarregue a página e reabra uma importação pela lista. Dados, pendências e resultados devem continuar disponíveis.
4. No terminal, pare e inicie os serviços preservando o volume:

```powershell
docker compose down
docker compose up -d --wait --wait-timeout 180
```

5. Confira novamente cadastros, importações e histórico. Não use `down -v` nesta verificação.

Se houver falha, anote o arquivo, o fornecedor, o identificador da importação e a mensagem exibida. Consulte `docker compose logs backend`. Depois de timeout, atualize a lista antes de repetir o envio.
