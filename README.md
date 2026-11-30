# Nexo ERP — Sistema de Gestão de Estoque, NF-e e PDV

Sistema web para controle de estoque multi-grupo, importação e conversão de NF-e (XML), geração de etiquetas com código de barras (Code 128) e frente de caixa (PDV), construído com **Java 17**, **Spring Boot 3** e **JDBC puro (SQL explícito)**.

![Java 17](https://img.shields.io/badge/Java-17%20LTS-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot 3](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![JDBC SQL](https://img.shields.io/badge/Persistencia-JDBC%20Puro%20%2B%20SQL-0284C7?style=flat-square)
![H2 Database](https://img.shields.io/badge/Banco%20de%20Dados-H2%20Embedded-1E3A8A?style=flat-square)
![POO](https://img.shields.io/badge/Arquitetura-POO%20em%20Camadas-475569?style=flat-square)

---

## Sobre o Projeto

O **Nexo ERP** cobre o ciclo operacional de um estoque comercial em uma interface web organizada por categorias de trabalho:

1. **Isolamento Multi-Grupo (Workspaces):** Criação de múltiplos grupos de trabalho independentes, cada um com seu próprio catálogo de produtos, notas fiscais, vendas e histórico de movimentações.
2. **Catálogo de Produtos (CRUD Completo):** Cadastro, listagem, busca por nome/SKU/categoria/código de etiqueta, edição e exclusão com validação de regras de negócio.
3. **Etiquetas com Código de Barras (Code 128 em SVG):** Geração dinâmica de etiquetas vetoriais (`NX-<grupo>-<id>`) prontas para impressão em folha A4 (de 1 a 100 etiquetas por lote).
4. **Consulta SQL de Estoque Baixo:** Busca parametrizada diretamente no banco de dados para identificar itens abaixo ou iguais a uma quantidade limite definida pelo usuário.
5. **Entrada por XML de NF-e com Revisão e Conversão:** Leitura segura do XML da Nota Fiscal Eletrônica, associação automática por SKU (ou criação de novo item) e conversão automática de unidades (ex.: compra em caixas `CX` convertida para unidades `UN` via fator multiplicador).
6. **Histórico de Notas Fiscais Importadas:** Painel listando todas as NF-e já dadas entrada no grupo, fornecedor, chave de acesso, produtos recebidos e total de unidades somadas.
7. **Frente de Caixa (PDV Transacional):** Busca rápida (inclusive por código da etiqueta), controle de carrinho, aplicação de desconto, formas de pagamento (*Dinheiro*, *Pix* e *Cartão*), cálculo automático de troco, emissão de comprovante e baixa atômica de estoque.
8. **Rastreabilidade de Movimentações e Controle de Acesso:** Registro automático de todas as entradas (`NF-e`) e saídas (`PDV`), além de autenticação por sessão com perfis **Administrador** (`ADMIN`) e **Operador** (`OPERADOR`).

---

## Interfaces do Sistema

### 1. Tela de Login e Autenticação
Acesso protegido por sessão HTTP (`AuthFilter`) e senhas criptografadas com `PBKDF2WithHmacSHA256` e *salt* aleatório.

![Tela de Login](docs/img/01-login.png)

---

### 2. Painel de Controle (Visão Geral / Dashboard)
Indicadores calculados em tempo real diretamente no banco de dados via funções agregadas SQL (`COUNT`, `SUM`, `CASE WHEN`), exibindo total de produtos, unidades disponíveis, alertas de estoque baixo e valor financeiro em estoque.

![Painel de Controle](docs/img/02-dashboard.png)

---

### 3. Catálogo de Produtos (CRUD) e Etiquetas Code 128
Gerenciamento de itens com status visual automático (*Disponível*, *Estoque baixo*, *Sem estoque*) e geração de etiquetas com código de barras vetorial SVG pela biblioteca **Google ZXing**.

![Catálogo de Produtos](docs/img/03-produtos.png)

![Impressão de Etiquetas Code 128](docs/img/04-etiqueta.png)

---

### 4. Consulta SQL Parametrizada de Estoque Baixo
Interface dedicada para filtrar produtos com quantidade menor ou igual ao limite informado (`WHERE grupo_id = ? AND quantidade <= ?`).

![Consultas de Estoque Baixo](docs/img/05-consultas.png)

---

### 5. Entrada por NF-e (XML) com Revisão e Fator de Conversão
Antes de alterar o estoque, o sistema lê o XML da nota fiscal, sugere a associação com produtos existentes pelo SKU e permite converter caixas ou fardos em unidades de venda (`qCom * fator`).

![Revisão de Importação de NF-e](docs/img/06-nfe-revisao.png)

---

### 6. Histórico de Notas Fiscais Importadas
Tela dedicada para auditoria de todas as notas fiscais recebidas, detalhando número, chave da NF-e, fornecedor, itens e quantidades adicionadas e data/hora da importação.

![Histórico de Notas Fiscais](docs/img/07-notas-fiscais.png)

---

### 7. Frente de Caixa (PDV)
Ponto de venda integrado ao estoque com busca por nome, SKU, ID ou código da etiqueta (`NX-grupo-id`), cálculo de subtotal, desconto, troco para pagamento em dinheiro e comprovante para impressão.

![PDV Completo](docs/img/08-pdv.png)

---

## Arquitetura e Programação Orientada a Objetos (POO)

O projeto foi desenhado sem uso de ORM/JPA (`@Entity`), utilizando **JDBC puro e SQL explícito** dentro de uma **Arquitetura em Camadas** (`AuthFilter` -> `Controller` -> `Service` -> `Repository` -> `Database`) para demonstrar com clareza os princípios de **Programação Orientada a Objetos**:

| Pilar / Conceito | Aplicação no Código | Benefício Técnico |
| :--- | :--- | :--- |
| **Abstração e Imutabilidade** | `record`s do Java 17 (`Produto`, `Resumo`, `Usuario`, `Grupo`, `VendaResult`, `NotaImportada`) e `BigDecimal` | Objetos de transporte imutáveis (`private final`), sem *boilerplate* e com precisão monetária exata. |
| **Encapsulamento** | Atributos `private final` nas camadas e métodos internos `private` (`validar()`, `derive()`, `private record Linha`) | Regras de negócio e criptografia ficam protegidas dentro dos *Services*, expondo apenas contratos públicos seguros. |
| **Herança (`extends`)** | `ProdutoNaoEncontradoException extends RuntimeException`, `AuthException extends RuntimeException` e `AuthFilter extends OncePerRequestFilter` | Especialização de classes base do Java e do Spring reaproveitando comportamento via `super(...)` e sobrescrita (`@Override`). |
| **Polimorfismo e Interfaces** | `SchemaInitializer` (`@Order(0)`) e `AuthService` (`@Order(1)`) implementam `CommandLineRunner`; uso de `AutoCloseable` no `try-with-resources` | Execução polimórfica na inicialização do sistema (criação de tabelas seguida da criação do admin) e fechamento automático de conexões JDBC. |
| **Composição e Baixo Acoplamento** | `Controller` -> `Service` -> `Repository` -> `Database` (Injeção via Construtor) | Cada classe possui responsabilidade única (SRP), facilitando manutenção, reuso (ex.: `CodigoBarrasController` reutilizando `ProdutoService`) e testes. |

---

## Banco de Dados e Persistência (H2 / SQL)

Na inicialização, a classe `SchemaInitializer` cria e migra automaticamente **7 tabelas relacionais** no banco **H2** (`./data/estoque.mv.db`): `grupos`, `usuarios`, `produtos`, `notas_fiscais`, `vendas`, `venda_itens` e `movimentacoes`, garantindo integridade com `PRIMARY KEY`, `FOREIGN KEY`, `CHECK (>= 0)` e índices únicos compostos por grupo (`(grupo_id, sku)` e `(grupo_id, chave)`).

* **Transações Atômicas (`ACID`):** Tanto a confirmação de entrada de uma **NF-e** (`NfeService`) quanto a finalização de uma **venda no PDV** (`VendaService`) operam com `connection.setAutoCommit(false)`, `commit()` e `rollback()`. Se qualquer item de uma venda não tiver estoque suficiente, a transação inteira é desfeita e nenhum item é descontado.

---

## Tecnologias Utilizadas

* **Back-end:**
  * **Java 17 (LTS)** — `record`, *Text Blocks*, `Optional`, `BigDecimal`, `try-with-resources` (`AutoCloseable`)
  * **Spring Boot 3.3.5 (`spring-boot-starter-web`)** — API REST, Servidor Tomcat 10 embutido, Injeção de Dependência e tratamento global de erros (`@RestControllerAdvice`)
  * **JDBC Puro (`java.sql.*`)** — `DriverManager`, `Connection`, `PreparedStatement` (prevenção contra *SQL Injection*) e `ResultSet`
  * **Google ZXing (`3.5.4`)** — Codificação de código de barras padrão **Code 128** renderizado em **SVG**
  * **Java DOM XML Parser & Java Crypto (`PBKDF2WithHmacSHA256`)** — Leitura segura de NF-e (com proteção XXE) e hash criptográfico de senhas
* **Banco de Dados:**
  * **H2 Database (`2.2.224`)** — Banco SQL relacional embutido com persistência em arquivo local (`./data/estoque.mv.db`)
* **Front-end:**
  * **HTML5, CSS3 e JavaScript Puro (ES6+)** — Interface SPA responsiva consumindo a API REST via `fetch` (`async/await`)
* **Build e Testes:**
  * **Apache Maven (`mvnw`)** + **JUnit 5**, **Spring Boot Test** e **AssertJ** (`ProdutoFlowTest` e `SchemaMigrationTest`)

---

## Estrutura de Pastas

```text
nexo-erp/
├── data/                                      # Banco de dados H2 persistido em arquivo (estoque.mv.db)
├── docs/img/                                  # Capturas de tela das interfaces do sistema
├── exemplos/                                  # Arquivos XML de NF-e para teste de importacao
│   ├── nfe-exemplo.xml
│   ├── nfe-exemplo-2.xml
│   ├── nfe-exemplo-3.xml
│   ├── nfe-exemplo-4.xml
│   └── nfe-exemplo-5.xml
├── src/
│   ├── main/
│   │   ├── java/com/juino/estoque/
│   │   │   ├── auth/                          # Login, sessao HTTP, hash PBKDF2, grupos e usuarios
│   │   │   ├── config/                        # Conexao JDBC (Database) e criacao/migracao SQL (SchemaInitializer)
│   │   │   ├── movimento/                     # Historico de entradas (NF-e) e saidas (PDV)
│   │   │   ├── nfe/                           # Parser XML seguro, previa, conversao, entrada e listagem de NF-e
│   │   │   ├── produto/                       # CRUD de produtos, dashboard (Resumo), consulta SQL e codigo Code 128
│   │   │   ├── shared/                        # Tratamento global orientado a objetos de excecoes (ApiErrorHandler)
│   │   │   ├── venda/                         # Regras transacionais do PDV, baixa atomica de estoque e troco
│   │   │   └── EstoqueApplication.java        # Ponto de entrada Spring Boot
│   │   └── resources/
│   │       ├── static/                        # Front-end Web (index.html, login.html, styles.css, app.js, login.js)
│   │       └── application.properties         # Configuracoes de porta, banco H2 e credenciais iniciais
│   └── test/java/com/juino/estoque/produto/   # Testes integrados automatizados (JUnit 5)
└── pom.xml                                    # Dependencias e configuracao do Maven
```

---

## Como Executar Localmente

### Pré-requisitos
* **Java 17 (JDK 17)** ou superior instalado.
* Não é necessário instalar servidor de banco de dados externo (o H2 cria o banco automaticamente na pasta `./data/`).

### 1. Clonar o repositório
```bash
git clone https://github.com/Juinuuuuw/nexo-erp.git
cd nexo-erp
```

### 2. Iniciar o servidor
No **Windows (PowerShell / CMD)**:
```powershell
.\mvnw.cmd spring-boot:run
```
No **Linux / macOS**:
```bash
./mvnw spring-boot:run
```
*(Ou, se já estiver compilado em `target/estoque-1.0.0.jar`, execute `java -jar target/estoque-1.0.0.jar`).*

### 3. Acessar no navegador
Abra **http://localhost:8080/login.html** e utilize a conta de administrador criada automaticamente na primeira execução:

* **E-mail:** `admin@nexo.local`
* **Senha:** `admin123`

Para testar a importação de notas fiscais, acesse a aba **Entrada por NF-e** no menu lateral e selecione qualquer um dos arquivos XML disponíveis na pasta [`exemplos/`](exemplos/).

---

## Testes Automatizados

O projeto possui suíte de testes integrados cobrindo autenticação, controle de permissão por perfil, CRUD, código de barras SVG, importação e conversão de NF-e, bloqueio de NF-e duplicada, venda no PDV com troco e isolamento entre grupos:

```powershell
.\mvnw.cmd test
```
