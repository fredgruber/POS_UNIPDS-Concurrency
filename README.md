# Servidor HTTP com Socket — Cardápio API

Exercício prático da pós-graduação **UNIPDS (Concurrency)**: implementação de um servidor HTTP utilizando `ServerSocket` / `Socket` e Virtual Threads (Java 25), com a classe `Database` em memória (thread-safe) para gerenciamento de itens do cardápio.

## Endpoints

- `GET /itens-cardapio` — Lista todos os itens do cardápio em JSON.
- `GET /itens-cardapio/total` — Retorna a quantidade total de itens do cardápio (`{"total": N}`).
- `POST /itens-cardapio` — Adiciona um novo item ao cardápio a partir de um JSON no corpo da requisição.
- `DELETE /itens-cardapio/apagar` — Apaga um item do cardápio informando o `id` em JSON (`{"id": 1}`).
- `PATCH /itens-cardapio/alterar-preco` — Altera o preço de um item do cardápio informando `id` e `preco` em JSON (`{"id": 2, "preco": 15.90}`).

## Estrutura do Projeto

- `src/Main.java` — Ponto de entrada que inicializa o `Database` e inicia o `HttpServerSocket` na porta `8080` (ou porta informada via argumento).
- `src/br/com/unipds/cardapio/model/ItemCardapio.java` — `record` imutável com validação dos campos do item (`id`, `nome`, `descricao`, `categoria`, `preco`).
- `src/br/com/unipds/cardapio/database/Database.java` — Banco de dados em memória thread-safe usando `ConcurrentHashMap` e `AtomicLong`, pré-populado com itens iniciais.
- `src/br/com/unipds/cardapio/json/JsonUtil.java` — Serialização e parsing de JSON sem dependências externas.
- `src/br/com/unipds/cardapio/server/HttpServerSocket.java` — Servidor HTTP via `ServerSocket` atendendo requisições concorrentes com Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`).

## Como Executar

Requisitos: **JDK 25** (sem dependências externas).

```bash
javac -d out $(find src -name "*.java")
java -cp out Main
```

Ou execute a classe `Main` diretamente pela IDE (IntelliJ IDEA).

## Testando com `curl`

### 1. Listar todos os itens do cardápio

```bash
curl -i http://localhost:8080/itens-cardapio
```

### 2. Consultar o total de itens do cardápio

```bash
curl -i http://localhost:8080/itens-cardapio/total
```

### 3. Adicionar um novo item ao cardápio

```bash
curl -i -X POST http://localhost:8080/itens-cardapio \
  -H "Content-Type: application/json" \
  -d '{"nome":"X-Bacon Artesanal","descricao":"Hambúrguer 180g com bacon crocante e queijo cheddar","categoria":"LANCHES","preco":32.90}'
```

Também é possível enviar apenas os campos obrigatórios (`nome` e `preco`):

```bash
curl -i -X POST http://localhost:8080/itens-cardapio \
  -H "Content-Type: application/json" \
  -d '{"nome":"Café Expresso","preco":6.50}'
```

### 4. Apagar um item do cardápio

```bash
curl -i -X DELETE http://localhost:8080/itens-cardapio/apagar \
  -H "Content-Type: application/json" \
  -d '{"id":1}'
```

### 5. Alterar o preço de um item do cardápio

```bash
curl -i -X PATCH http://localhost:8080/itens-cardapio/alterar-preco \
  -H "Content-Type: application/json" \
  -d '{"id":2,"preco":15.90}'
```

## Testando com Postman

Importe o arquivo `postman/Cardapio_API.postman_collection.json` no Postman (**Import** > selecione o arquivo JSON). A coleção já inclui a variável `baseUrl` (`http://localhost:8080`) e scripts de teste automáticos para todos os endpoints e cenários de erro (`200`, `201`, `400`, `404` e `405`).

