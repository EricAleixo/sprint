# Sprint — Funcionalidades

**Sprint** é uma CLI em Java 21 (picocli + JLine + Jackson) que leva um projeto Spring Boot "do zero ao CRUD na velocidade de um sprint". Ela cria projetos, detecta o que já existe e gera código no estilo Rails/Nest.

## Comandos

| Comando | Alias | O que faz |
|---|---|---|
| `sprint new spring [nome]` | — | Assistente interativo que cria um projeto Spring Boot via start.spring.io |
| `sprint init` | — | Detecta o projeto atual e cria o `sprint.json` |
| `sprint jpa:init` | — | Configura datasource + JPA no `application.properties` |
| `sprint generate <gerador>` | `g` | Gera código (controller, service, model, dto…) |
| `sprint info` | — | Mostra Java, SO e diretório atual |
| `sprint greet <nome>` | — | Saudação (`--upper` para maiúsculas) |

## 1. Criação de projetos — `sprint new spring`

- Assistente interativo (nome, groupId, build, linguagem, versões, empacotamento, dependências).
- Usa o **start.spring.io** (metadados e download reais) e extrai o projeto na pasta escolhida.
- Build: `maven`, `gradle` ou `gradle-kotlin`. Linguagem: `java`, `kotlin` ou `groovy`. Empacotamento: `jar` ou `war`.
- Seleção múltipla de dependências, com pré-seleção via `--deps web,data-jpa,lombok`.
- `--list-deps` lista todos os ids de dependências disponíveis.
- Flags: `-g/--group`, `-b/--build`, `-l/--language`, `--java`, `--boot`, `--packaging`, `-d/--deps`, `--dir`.
- `-y/--yes` roda sem perguntas (bom para scripts/CI).
- Avisa antes de gerar por cima de uma pasta existente.
- Trata erro de rede com mensagem clara e Ctrl+C com saída limpa (código 130).

## 2. Detecção de projeto — `sprint init`

Lê `pom.xml`, `build.gradle` ou `build.gradle.kts` e mostra um checklist do que foi encontrado:

- Spring Boot, Web (MVC/WebFlux), Spring Data JPA, Validation, Lombok
- Ferramenta de migrations (Flyway ou Liquibase)
- Banco de dados (PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, H2)

Descobre o **pacote base** pela classe `@SpringBootApplication` e grava o `sprint.json`.
As dependências **não** ficam no arquivo: são relidas do build a cada comando, então adicionar `flyway-core` já libera as migrations.

## 3. Configuração — `sprint.json`

| Campo | Padrão |
|---|---|
| `framework` / `language` | `spring` / `java` (ou `kotlin`) |
| `basePackage` | detectado |
| `sourceDir` / `resourcesDir` | `src/main/java` / `src/main/resources` |
| `packages` | `controller`, `service`, `model`, `repository`, `dto`, `exception` (customizáveis) |
| `apiPrefix` | `/api` |
| `database` | `auto` |
| `migrationVersioning` | `sequential` |

Campos desconhecidos são ignorados, então o arquivo é compatível com versões futuras.

## 4. Geradores — `sprint g <gerador>`

| Gerador | Alias | Gera |
|---|---|---|
| `scaffold` | `resource` | CRUD completo: model, repository, DTOs, service, controller, exceptions e migration |
| `model` | `entity` | Entidade JPA (com ou sem Lombok) |
| `repository` | `repo` | Repository Spring Data JPA |
| `dto` | — | `<Nome>Request` (com validações) e `<Nome>Response` |
| `service` | — | Service; `--crud` liga ao repository e aos DTOs |
| `controller` | — | `@RestController`; ações `index show create update destroy` ou `--crud` |
| `exception` | `error` | Exception, opcionalmente com `@ResponseStatus` (`-s 404`) |
| `migration` | — | SQL de migration para Flyway ou Liquibase |

Extras de qualidade nos geradores:

- **Validation:** com `starter-validation`, os DTOs recebem `@NotBlank`, `@NotNull`, `@Valid` etc.
- **Tratamento de erros:** gera um `GlobalExceptionHandler` com erros de validação no formato **RFC 7807**, e uma `NotFoundException` para o CRUD.
- **Migrations:** nomes como `create_products_table` ou `add_price_to_products`. Flyway usa `db/migration`; Liquibase usa `db/changelog/changes` com `--changeset`. Migrations são imutáveis: se já existe uma com esse nome, nenhuma outra é gerada.
- **Dialetos SQL:** colunas de id e tipos adaptados para PostgreSQL, MySQL/MariaDB e genérico.
- **Seguro por padrão:** não sobrescreve arquivos existentes; use `-f/--force`.
- **`--dry-run`:** mostra o que seria criado sem escrever nada.
- **Nomes inteligentes:** `Product`, `order-item`, `OrderItem` e `order_item` viram as convenções certas (Pascal, camel, snake, plural).
- **Sem Flyway/Liquibase** o scaffold pula a migration e avisa.

### Sintaxe de campos

```
nome:tipo        obrigatório
nome:tipo?       opcional
nome:tipo:unique único
```

| Tipo | Aliases | Java | SQL |
|---|---|---|---|
| `string` | `str` | `String` | `VARCHAR(255)` |
| `text` | — | `String` | `TEXT` |
| `int` | `integer` | `Integer` | `INTEGER` |
| `long` | `bigint` | `Long` | `BIGINT` |
| `decimal` | `money`, `bigdecimal` | `BigDecimal` | `NUMERIC(19, 2)` |
| `double` | `float` | `Double` | `DOUBLE PRECISION` |
| `boolean` | `bool` | `Boolean` | `BOOLEAN` |
| `date` | — | `LocalDate` | `DATE` |
| `datetime` | `timestamp` | `LocalDateTime` | `TIMESTAMP` / `DATETIME` (MySQL) |
| `uuid` | — | `UUID` | `UUID` / `CHAR(36)` (MySQL) |

Sem campos na linha de comando, em terminal interativo o Sprint pergunta um a um (nome, tipo e obrigatoriedade).

```bash
sprint g scaffold Product name:string price:decimal sku:string:unique
sprint g exception ProductLocked -s 409
sprint g migration add_price_to_products price:decimal
```

## 5. Banco de dados — `sprint jpa:init`

Escreve datasource + JPA no `application.properties` conforme o driver detectado.

- Drivers: PostgreSQL, MySQL, MariaDB, SQL Server, Oracle e H2 (em memória), cada um com porta, usuário e senha padrão de dev.
- Opções: `--host`, `--port`, `-n/--database`, `-u/--username`, `-p/--password`, `--ddl-auto`, `--show-sql`.
- `ddl-auto` sugerido de forma inteligente: `validate` quando há migrations, `update` caso contrário.
- Não sobrescreve chaves existentes (`=` mantida); `-f` troca os valores.
- Mostra um diff do que foi adicionado (`+`), trocado (`~`) e mantido (`=`).
- Sugere o comando **Docker** para subir um banco local.
- `-y` roda sem perguntas e `--dry-run` só mostra o resultado.
- Avisa quando o projeto usa `application.yml` (por ora só escreve `.properties`).

## 6. Experiência no terminal

- Banner ASCII com gradiente em 256 cores.
- Prompts interativos: texto com validação, confirmação, seleção única e múltipla.
- Personalidade própria: mensagens bem-humoradas e comentários sobre as escolhas.
- Códigos de saída consistentes (`0` ok, `1` erro, `2` uso incorreto, `130` cancelado).
- Distribuição em um único `sprint.jar` (maven-shade) com atalho `bin/sprint`.

## Requisitos

- Java 21+
- Maven (para compilar): `mvn package`
- Rede, apenas para `sprint new spring`
