# Sprint

> Do zero ao CRUD na velocidade de um sprint.

**Sprint** é uma CLI em Java 21 que cria projetos Spring Boot, detecta o que já existe neles e gera código no estilo Rails/Nest: scaffold, entidades, DTOs, services, controllers, exceptions e migrations.

## Requisitos

- Java 21+
- Maven, para compilar
- Acesso à rede, só para `sprint new spring`

## Instalação

Clone e compile (igual em qualquer sistema):

```bash
git clone <url-do-repositorio>
cd sprint
mvn package
```

O build gera `target/sprint.jar`, um jar único criado com o maven-shade. Ele roda em qualquer sistema:

```bash
java -jar target/sprint.jar <comando>
```

Para usar `sprint` de qualquer lugar, siga o passo do seu sistema.

### Linux / macOS

O atalho `bin/sprint` é um script bash. Crie um link simbólico para ele:

```bash
chmod +x bin/sprint
sudo ln -s "$(pwd)/bin/sprint" /usr/local/bin/sprint
```

Depois é só rodar `sprint <comando>`.

### Windows

O atalho é o `bin\sprint.cmd`. No Windows, links simbólicos pedem permissão de administrador, então o caminho mais simples é adicionar a pasta `bin` ao `PATH`.

PowerShell, dentro da pasta do projeto:

```powershell
[Environment]::SetEnvironmentVariable("Path", $env:Path + ";" + (Resolve-Path .\bin).Path, "User")
```

Feche e abra o terminal, e então rode `sprint <comando>`.

Pela interface: *Configurações do sistema → Variáveis de ambiente → Path → Novo* e informe o caminho completo da pasta `bin`.

Se preferir um link simbólico mesmo (PowerShell como administrador):

```powershell
New-Item -ItemType SymbolicLink -Path "C:\Windows\sprint.cmd" -Target "$((Get-Location).Path)\bin\sprint.cmd"
```

No Git Bash ou no WSL, use os passos de Linux.

> Se o banner ou as cores aparecerem quebrados no `cmd.exe`, use o Windows Terminal ou rode `chcp 65001`.

## Início rápido

```bash
# 1. Cria um projeto Spring Boot pelo assistente interativo
sprint new spring meu-app

# 2. Dentro do projeto, detecta o que ele usa e cria o sprint.json
cd meu-app
sprint init

# 3. Configura o banco (datasource + JPA)
sprint jpa:init

# 4. Gera um CRUD completo
sprint g scaffold Product name:string price:decimal sku:string:unique
```

## Comandos

| Comando | Alias | O que faz |
|---|---|---|
| `sprint new spring [nome]` | | Assistente interativo que cria um projeto Spring Boot via start.spring.io |
| `sprint init` | | Detecta o projeto atual e cria o `sprint.json` |
| `sprint jpa:init` | | Configura datasource e JPA no `application.properties` |
| `sprint generate <gerador>` | `g` | Gera código (controller, service, model, dto...) |
| `sprint info` | | Mostra Java, SO e diretório atual |
| `sprint greet <nome>` | | Saudação (`--upper` para maiúsculas) |

Use `--help` em qualquer comando para ver todas as opções.

### `sprint new spring`

- Assistente interativo: nome, groupId, build, linguagem, versões, empacotamento e dependências.
- Build: `maven`, `gradle` ou `gradle-kotlin`. Linguagem: `java`, `kotlin` ou `groovy`. Empacotamento: `jar` ou `war`.
- Flags: `-g/--group`, `-b/--build`, `-l/--language`, `--java`, `--boot`, `--packaging`, `-d/--deps`, `--dir`.
- `--list-deps` lista os ids de dependências disponíveis.
- `-y/--yes` roda sem perguntas, o que ajuda em scripts e CI.

```bash
sprint new spring loja -b maven -l java --deps web,data-jpa,lombok -y
```

### `sprint init`

Lê `pom.xml`, `build.gradle` ou `build.gradle.kts` e mostra um checklist do que encontrou:

- Spring Boot, Web (MVC/WebFlux), Spring Data JPA, Validation e Lombok
- Flyway ou Liquibase
- Banco de dados: PostgreSQL, MySQL, MariaDB, SQL Server, Oracle ou H2

Descobre o pacote base pela classe `@SpringBootApplication` e grava o `sprint.json`. As dependências não ficam no arquivo. Elas são relidas do build a cada comando, então adicionar `flyway-core` já libera as migrations.

### `sprint jpa:init`

Escreve datasource e JPA no `application.properties` conforme o driver detectado.

- Opções: `--host`, `--port`, `-n/--database`, `-u/--username`, `-p/--password`, `--ddl-auto`, `--show-sql`.
- Sugere `ddl-auto=validate` quando há migrations e `update` caso contrário.
- Não sobrescreve chaves existentes. Use `-f` para trocar os valores.
- Mostra um diff do que foi adicionado, trocado ou mantido.
- Sugere o comando Docker para subir um banco local.
- `-y` roda sem perguntas e `--dry-run` só mostra o resultado.

## Geradores

```bash
sprint g <gerador> <Nome> [campos...]
```

| Gerador | Alias | Gera |
|---|---|---|
| `scaffold` | `resource` | CRUD completo: model, repository, DTOs, service, controller, exceptions e migration |
| `model` | `entity` | Entidade JPA, com ou sem Lombok |
| `repository` | `repo` | Repository Spring Data JPA |
| `dto` | | `<Nome>Request` (com validações) e `<Nome>Response` |
| `service` | | Service. `--crud` liga ao repository e aos DTOs |
| `controller` | | `@RestController` com as ações `index show create update destroy` ou `--crud` |
| `exception` | `error` | Exception, opcionalmente com `@ResponseStatus` (`-s 404`) |
| `migration` | | SQL de migration para Flyway ou Liquibase |

```bash
sprint g scaffold Product name:string price:decimal sku:string:unique
sprint g exception ProductLocked -s 409
sprint g migration add_price_to_products price:decimal
```

### Sintaxe de campos

```
nome:tipo          obrigatório
nome:tipo?         opcional
nome:tipo:unique   único
```

| Tipo | Aliases | Java | SQL |
|---|---|---|---|
| `string` | `str` | `String` | `VARCHAR(255)` |
| `text` | | `String` | `TEXT` |
| `int` | `integer` | `Integer` | `INTEGER` |
| `long` | `bigint` | `Long` | `BIGINT` |
| `decimal` | `money`, `bigdecimal` | `BigDecimal` | `NUMERIC(19, 2)` |
| `double` | `float` | `Double` | `DOUBLE PRECISION` |
| `boolean` | `bool` | `Boolean` | `BOOLEAN` |
| `date` | | `LocalDate` | `DATE` |
| `datetime` | `timestamp` | `LocalDateTime` | `TIMESTAMP` / `DATETIME` (MySQL) |
| `uuid` | | `UUID` | `UUID` / `CHAR(36)` (MySQL) |

Sem campos na linha de comando, em terminal interativo o Sprint pergunta um a um: nome, tipo e obrigatoriedade.

### Comportamento dos geradores

- **Seguro por padrão:** não sobrescreve arquivos existentes. Use `-f/--force` para sobrescrever.
- **`--dry-run`:** mostra o que seria criado sem escrever nada.
- **Validation:** com `starter-validation`, os DTOs recebem `@NotBlank`, `@NotNull`, `@Valid` etc.
- **Tratamento de erros:** gera um `GlobalExceptionHandler` com erros de validação no formato RFC 7807 e uma `NotFoundException` para o CRUD.
- **Migrations:** nomes como `create_products_table` ou `add_price_to_products`. Flyway usa `db/migration` e Liquibase usa `db/changelog/changes`. Migrations são imutáveis: se já existe uma com esse nome, nenhuma outra é gerada.
- **Dialetos SQL:** ids e tipos adaptados para PostgreSQL, MySQL/MariaDB e genérico.
- **Nomes inteligentes:** `Product`, `order-item`, `OrderItem` e `order_item` viram as convenções certas (Pascal, camel, snake e plural).
- **Sem Flyway/Liquibase** o scaffold pula a migration e avisa.

## Configuração: `sprint.json`

Criado por `sprint init` na raiz do projeto.

| Campo | Padrão |
|---|---|
| `framework` / `language` | `spring` / `java` (ou `kotlin`) |
| `basePackage` | detectado |
| `sourceDir` / `resourcesDir` | `src/main/java` / `src/main/resources` |
| `packages` | `controller`, `service`, `model`, `repository`, `dto`, `exception` (customizáveis) |
| `apiPrefix` | `/api` |
| `database` | `auto` |
| `migrationVersioning` | `sequential` |

Campos desconhecidos são ignorados, então o arquivo continua compatível com versões futuras.

## Códigos de saída

| Código | Significado |
|---|---|
| `0` | Sucesso |
| `1` | Erro |
| `2` | Uso incorreto |
| `130` | Cancelado (Ctrl+C) |

## Estrutura do projeto

```
src/main/java/org/aleixo/
├── Main.java
├── cli/        # comandos picocli e CommandRunner
├── generate/   # geradores, detecção de projeto e sprint.json
├── spring/     # cliente do start.spring.io e assistente do new spring
├── ui/         # banner, cores ANSI e personalidade
└── util/       # utilitários de console
```

## Tecnologias

- [picocli](https://picocli.info/): parsing de comandos
- [JLine](https://github.com/jline/jline3): prompts interativos
- [Jackson](https://github.com/FasterXML/jackson): leitura e escrita do `sprint.json` e dos metadados do start.spring.io

## Documentação adicional

Veja o [FUNCIONALIDADES.md](FUNCIONALIDADES.md) para o detalhamento completo.
