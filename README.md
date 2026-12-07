# Nureal Database IDE 

IDE para desenvolvedores de banco de dados. Desktop, multiplataforma (Windows, macOS e
Linux — ver [Compatibilidade multiplataforma](#compatibilidade-multiplataforma)),
com suporte a **MySQL**, **PostgreSQL** e **SQLite**. Foco principal: **autocomplete
ultrarrápido** ao editar SQL.

## Status: protótipo em evolução (v0.4)

O que já funciona:

- **Gerenciador de conexões persistente**: conexões salvas em arquivo na pasta do
  usuário, listadas no painel esquerdo. Duplo-clique conecta. Nova/Editar/Excluir,
  com botão **"Testar conexão"** no formulário para validar host/porta/usuário/senha
  antes de salvar (sem precisar sair do formulário e conectar de verdade primeiro)
- Conexão MySQL, PostgreSQL ou SQLite, com senha opcional (salva cifrada ou solicitada ao conectar)
- Leitura da estrutura do banco em **uma única consulta** ao `information_schema`
- Cache de metadados em memória (autocomplete nunca consulta o banco ao digitar)
- **Autocomplete sensível ao contexto do cursor**:
  - após `FROM`/`JOIN`/`UPDATE`/`INTO` → sugere tabelas
  - após `alias.` ou `tabela.` → sugere as colunas daquela tabela (resolve o alias)
  - demais posições → palavras-chave + tabelas + colunas
- Editor SQL com syntax highlighting; execução com F5; resultados em grade
- **Resultados grandes sem travar**: a grade lê em páginas de 200 linhas sob demanda
  (cursor no servidor), **sem rodar `COUNT(*)` antes** — o total exato só é contado
  se você pedir. "Carregar tudo" lê em lotes, pode ser cancelado sem perder o que já
  veio e pausa sozinho se a memória da aplicação ficar quase cheia. Um resultado
  parcial (cursor liberado após 15 min sem uso, reexecução, erro, queda de conexão)
  aparece como "parcial" na barra, nunca com um total falso. Exportar CSV/JSON grava
  linha a linha em segundo plano; o Excel respeita os limites do formato (continua
  em outra aba após 1.048.576 linhas)
- **10 temas** (Configurações → Aparência → Tema, ou Ctrl+Shift+P "Tema:"), do mais
  confortável ao mais clássico: escuros Grafite suave, Nord, Gruvbox, Escuro padrão,
  One Dark e Solarized; claros Névoa, Papel (sépia), Claro padrão e Solarized. Cada
  tema pinta janela, grade e editor com a mesma paleta (contraste mínimo WCAG AA no
  código) e a escolha fica salva em `~/.nureal-ide/theme.conf`.
- **Formatador de SQL** (Ctrl+Shift+F) com 6 estilos, do mais compacto ao mais
  clássico (Compacto, Uma cláusula por linha, Padrão, Vírgula no início,
  Tabulado e Rio), caixa de palavra-chave (MAIÚSCULAS / minúsculas / como
  digitado), recuo de 2 ou 4 espaços e **regra da maioria para
  caixa de alias**: conta quantos alias de tabela/coluna o usuário escreveu
  maiúsculo vs. minúsculo e normaliza todos (definição + toda referência
  `alias.coluna`) para a maioria — protege contra o MySQL enxergar `p` e `P`
  como alias diferentes na mesma instrução
- **Faixa de contexto do workspace**, colada acima das abas do editor SQL,
  com cor própria por conexão: mostra sem ambiguidade a qual conexão/banco/
  esquema qualquer instrução da aba ativa será enviada ao Executar — essencial
  com várias conexões abertas ao mesmo tempo
- **Troca rápida entre conexões ativas**: o card "Conexão Ativa" da barra
  lateral mostra um ícone com a contagem de conexões conectadas agora (2+);
  um clique abre um menu com todas elas, para focar em outra sem desconectar
  as demais
- **Janela com decoração customizada** (FlatLaf): sem a barra de título nativa
  do Windows — logo da marca, título e os botões de minimizar/maximizar/
  fechar seguem o tema claro/escuro da IDE; arrastar, redimensionar,
  maximizar em duplo-clique e Aero Snap continuam funcionando normalmente
- **Assistente de DDL guiado** (menu de contexto: "Nova tabela..." / "Alterar
  tabela..."): cria uma tabela do zero ou adiciona colunas/chaves estrangeiras/
  índices a uma existente — no modo alterar, colunas/FKs/índices existentes
  também podem ser editados (MODIFY COLUMN) ou marcados para remoção (DROP
  COLUMN/FOREIGN KEY/INDEX), com confirmação extra antes de executar qualquer
  remoção; renomear coluna e remover a chave primária ficam fora do escopo
  guiado —, com abas para colunas, FKs, índices, **sugestões automáticas de normalização**
  (chave primária ausente, tipos de dado, grupos repetitivos, dependência
  parcial/transitiva, índices de FK ausentes) e pré-visualização do DDL já
  formatado antes de executar
- **Inspetor Flutuante de Chave Estrangeira**: botão direito num valor de FK
  no resultado (ex.: o `5` da coluna `cliente_id`) → "Visualizar Origem" abre
  uma janela **não-modal** (não bloqueia a IDE, pode ser arrastada/redimensionada/
  levada para outro monitor) já filtrada pelo registro de origem, com barra de
  filtro editável por coluna referenciada (apagar/trocar o valor ou limpar para
  ver todos os registros). A grade interna é um resultado de verdade — suporta
  o mesmo menu de contexto, inclusive abrir **outro** inspetor a partir de uma
  FK vista dentro do inspetor (navegação em cadeia pelas relações)
- **Confirmação de segurança** antes de rodar comandos de risco (DELETE/UPDATE
  sem WHERE, DROP, TRUNCATE, ALTER/CREATE/RENAME)
- **Exportação dos resultados para Excel** (.xlsx, via Apache POI/SXSSF)
- Browser de objetos (árvore de tabelas/colunas)
- **Ambiente da conexão** (Desenvolvimento, Homologação, Produção) no cadastro: selo
  colorido no cartão de conexão e aba da conexão em vermelho em produção; em **Produção**,
  qualquer escrita (INSERT/UPDATE/DELETE/DDL/CALL/GRANT...) pede confirmação extra.
  Conexões antigas recebem o ambiente deduzido do nome ("prod" → Produção). O contorno
  na cor do ambiente em volta da área de cada conexão vem desligado e pode ser ligado em
  Configurações › Layout
- **Abas de conexão e de script com largura fixa** (uniformes): nomes longos aparecem
  cortados com "…" e o nome completo fica na dica da aba
- **Barra superior**: `Executar ▾` (instrução sob o cursor com `Ctrl+Shift+Enter`, script
  inteiro), que vira **Parar** durante a execução (`Esc` também cancela); `Formatar ▾`;
  **Plano** de execução (`Ctrl+Shift+E`); `Salvar ▾` (`Ctrl+Shift+S` salva como nova);
  cartão de contexto com ambiente, conexão e **seletor de esquema**
- **Paleta de comandos** (`Ctrl+Shift+P`): busca qualquer ação ou objeto do esquema pelo
  nome (sem diferenciar maiúsculas nem acentos)
- **Painel lateral acoplável** (Objetos, SQLs abertos, Favoritos, Histórico): fixado ao
  lado do editor com largura ajustável, flutuante sobre o editor ou em janela separada
  (botões no cabeçalho do painel); clicar no item ativo do rail recolhe. Atalhos:
  `Ctrl+B` mostra/recolhe, `Ctrl+1`…`Ctrl+4` abrem cada seção, `Ctrl+Shift+B` esconde
  rail e painel; `Ctrl+Shift+1` expande/recolhe o editor e `Ctrl+Shift+2` os resultados
  (mesmos botões de expandir do editor e do cabeçalho dos resultados), `Ctrl+Shift+3`…`6`
  mostram/recolhem Objetos, SQLs abertos, Favoritos e Histórico. O item **Ferramentas** (rodapé do rail) reúne backup, usuários, monitor,
  status do servidor e eventos — desabilitados, com o motivo, quando o banco conectado não
  oferece o recurso

## Onde as conexões são salvas

```
<pasta do usuário>/.nureal-ide/connections.conf
```

> A senha, quando "Salvar senha" está marcado, é cifrada com **AES-256/GCM**
> usando uma chave própria desta instalação, gerada no primeiro uso e guardada em
> `~/.nureal-ide/.connections.key` (permissões restritas ao dono do perfil).
> Isto **não é** um cofre do sistema operacional (Windows Credential Manager/DPAPI):
> quem tiver acesso total ao perfil do usuário pode, em teoria, achar a chave.
> Próximo passo: mover a guarda da chave para o Windows Credential Manager (via DPAPI).

## Estrutura do código

As pastas seguem o que o app faz, na ordem do dia do analista: conectar,
escrever SQL, executar, ler o resultado, navegar pelos objetos. O nome da
pasta diz o assunto; o nome da classe diz o papel.

```
src/main/java/com/nureal/ide/
  App.java              ponto de entrada
  inicializacao/        monta os objetos do app uma vez (ComposicaoRaiz)
  janela/               janela principal: abas, layout, barra lateral
  conexao/              conectar, testar, pool, sessão de cada terminal, reconexão
    tela/               painel de conexões, formulário, card da conexão ativa
  dialeto/              contrato por banco (DatabaseDialect) e registro de drivers
    mysql/ postgresql/ sqlite/
  editor/               editor SQL: realce, dobras, desfazer, índice de instruções
    autocompletar/      sugestões pelo contexto do cursor
    formatacao/         formatador SQL e preferências
  execucao/             rodar scripts: divisão por dialeto, motor, risco, plano
  resultados/           área de resultados, inspetor de FK, visualizador de célula
    grade/              tabela de resultados: cabeçalho, seleção, cópia, menus
    celulas/            exibição por tipo (número, data, binário...)
    filtros/            filtro inteligente e por coluna
    edicao/             editar a grade e gravar no banco
    exportacao/         Excel, CSV, JSON
  objetos/              árvore de objetos e ações (DDL, transferir dados)
    metadados/          leitura e cache de tabelas, colunas, chaves, índices
    diagramaer/         diagrama entidade-relacionamento
  historico/            histórico de execuções, consultas salvas, sessão
  ferramentas/          extras de uso eventual, fora do caminho principal
    assistenteddl/ administracao/ populador/ backup/ exportacaorelacional/ importacaocsv/
  atualizacao/          checagem de nova versão no GitHub
  compartilhado/        design system e utilitários sem regra de negócio
```

Onde colocar código novo: na pasta do assunto. Se o assunto ainda não existe,
ele vira uma pasta nova nesse nível, não um arquivo em `compartilhado/`.

O ponto de extensão multi-banco é `dialeto/DatabaseDialect`: cada banco novo
é uma subpasta de `dialeto/` com uma implementação, sem alterar o resto.

## Como rodar

### Eclipse
1. *File → Import → Maven → Existing Maven Projects*
2. Selecione a pasta `nureal-database-ide`
3. Deixe o Maven baixar as dependências
4. Rode `com.nureal.ide.App` como *Java Application*

### Linha de comando
```bash
mvn compile
mvn exec:java
```

## Gerar o instalador e publicar no GitHub (Releases)

O projeto já vem com um workflow do GitHub Actions (`.github/workflows/release.yml`)
que, **ao publicar uma tag**, compila tudo e gera automaticamente os instaladores das
3 plataformas em paralelo, cada um com a Java embutida (quem baixar não precisa ter
Java instalado):

| Plataforma | Arquivo(s) | Job |
|---|---|---|
| Windows 10 ou superior | `.exe` (uso comum) e `.msi` (silencioso/TI) | `windows-installer` |
| macOS — Apple Silicon | `.dmg` (sufixo `-arm64`) | `macos-installer` (runner `macos-14`) |
| macOS — Intel | `.dmg` (sufixo `-x64`) | `macos-installer` (runner `macos-15-intel`) |
| Linux (qualquer distro) | `.AppImage` | `linux-installer` |
| Linux (Debian/Ubuntu) | `.deb` | `linux-installer` |

Um job final (`publish-release`) espera os 3 anteriores terminarem e publica todos os
artefatos juntos num único GitHub Release.

### Primeira vez: subir o projeto para o GitHub
```bash
cd nureal-database-ide
git init
git add .
git commit -m "Nureal Database IDE"
git branch -M main
git remote add origin https://github.com/<seu-usuario>/<seu-repo>.git
git push -u origin main
```

### Publicar uma versão (gera todos os instaladores sozinho)
```bash
git tag v0.1.0
git push origin v0.1.0
```
Isso dispara o workflow. Em alguns minutos, vá em **Releases** no GitHub: o `.exe`,
o `.msi`, os dois `.dmg`, o `.deb` e o `.AppImage` estarão lá para download (o `.jar`
portátil é gerado só como etapa intermediária do build — não é publicado no Release,
já que não é um executável/instalador).
Para uma nova versão, repita com `v0.2.0`, etc.

### Instalar em outra máquina
- **Windows**: baixe o `.exe` (uso comum: dê duplo-clique e instale, Windows 10 ou
  superior) **ou** o `.msi` (instalação silenciosa/TI — `msiexec /i arquivo.msi`,
  Group Policy, SCCM). Como nenhum dos dois é assinado digitalmente, o SmartScreen
  pode avisar "O Windows protegeu o computador" — clique em *Mais informações* →
  *Executar assim mesmo*.
- **macOS**: baixe o `.dmg` da sua arquitetura (`-arm64` para Apple Silicon M1/M2/M3/M4,
  `-x64` para Intel), abra e arraste para Aplicativos. O `.dmg` **não é assinado/
  notarizado** (não há conta Apple Developer configurada neste repositório) — se o
  Gatekeeper bloquear a abertura, clique com o botão direito no app → *Abrir*, ou rode
  `xattr -cr "Nureal Database IDE.app"` no Terminal.
- **Linux**: instale o `.deb` (`sudo dpkg -i *.deb` em Debian/Ubuntu) **ou** dê
  permissão de execução ao `.AppImage` (`chmod +x *.AppImage`) e rode direto, sem
  instalar nada — funciona em qualquer distro.

### (Opcional) Gerar o instalador localmente
Precisa de JDK 17+ com `jpackage`.

**Windows** (adicionalmente, [WiX Toolset 3.x](https://github.com/wixtoolset/wix3/releases)):
```powershell
mvn -DskipTests package
mkdir target\dist
copy target\nureal-database-ide.jar target\dist\
jpackage --type exe --name "Nureal Database IDE" --app-version 0.1.0 `
  --input target\dist --main-jar nureal-database-ide.jar `
  --main-class com.nureal.ide.App --dest target\installer `
  --win-menu --win-shortcut
```

**macOS**:
```bash
mvn -DskipTests package
mkdir -p target/dist && cp target/nureal-database-ide.jar target/dist/
jpackage --type dmg --name "Nureal Database IDE" --app-version 0.1.0 \
  --input target/dist --main-jar nureal-database-ide.jar \
  --main-class com.nureal.ide.App --dest target/installer
```

**Linux** (`.deb`; para `.AppImage` ver os passos do workflow, que usa o
`appimagetool`):
```bash
mvn -DskipTests package
mkdir -p target/dist && cp target/nureal-database-ide.jar target/dist/
jpackage --type deb --name "Nureal Database IDE" --app-version 0.1.0 \
  --input target/dist --main-jar nureal-database-ide.jar \
  --main-class com.nureal.ide.App --dest target/installer \
  --linux-shortcut
```

## Compatibilidade multiplataforma

O código já é escrito para rodar em Windows, macOS e Linux sem caminhos condicionais
por sistema operacional na maior parte da IDE (Swing + JDK puro). Pontos que merecem
atenção:

- **Persistência de conexões e chave de criptografia** (`ConnectionStore`/`LocalVault`):
  usa `System.getProperty("user.home")` (funciona nos 3 sistemas) e trata a ausência de
  permissões POSIX no Windows com um `catch` dedicado — já testado/pensado para os 3.
- **Fonte da interface**: a lista de fontes preferidas já inclui `Segoe UI` (Windows),
  `SF Pro Text` (macOS) e `Noto Sans`/`DejaVu Sans`/`Liberation Sans` (Linux), com
  fallback para a fonte padrão do sistema se nenhuma bater.
- **Backup/Restore via `mysqldump`/`mysql`** (`MySqlDumpRunner`): chama os binários
  pelo nome (resolvido via `PATH`), sem caminho fixo de nenhum SO — funciona em
  qualquer plataforma desde que o MySQL Client Tools esteja instalado.
- **Checagem de atualização** (`UpdateChecker`): consulta o último Release no GitHub e
  avisa (faixa discreta no topo da janela) quando há versão nova — comportamento
  **igual nos 3 sistemas**. A instalação em si é sempre manual: o botão "Baixar" só
  abre a página do Release no navegador; a IDE não baixa nem executa nenhum
  instalador sozinha (mais simples e sem as particularidades de cada instalador por
  plataforma).
- **Atalhos de teclado**: quase todos usam `Ctrl` (ex.: `Ctrl+Enter` para executar,
  `Ctrl+Shift+F` para formatar; exceções: teclas de função como `F5`/`F12` e `Esc`). Os atalhos
  da janela podem ser trocados em **Configurações › Aplicativo › Atalhos de teclado...**
  (gravados em `~/.nureal-ide/shortcuts.conf`; os do editor SQL ficam fixos). Funciona em macOS (o teclado tem uma tecla Ctrl),
  mas não segue a convenção nativa do Mac de usar `Cmd` — puramente cosmético, não
  impede o uso.
- **Barra de título customizada** (`JFrame.setDefaultLookAndFeelDecorated`, via
  FlatLaf): suportada nos 3 sistemas pelo FlatLaf, com aparência um pouco menos
  "nativa" no macOS do que no Windows/Linux (limitação conhecida do FlatLaf, não
  específica desta IDE).

Nada encontrado que impeça a IDE de abrir/funcionar em macOS ou Linux — o app nunca
tinha sido empacotado/testado nessas plataformas antes (só existia instalador
Windows), então vale um teste manual do `.dmg`/`.AppImage`/`.deb` gerados pelo
workflow antes de anunciar suporte oficial.

## Requisitos

- JDK 17+ (apenas para desenvolver/compilar — o instalador já embute o Java)
- Um servidor MySQL ou PostgreSQL acessível, ou um arquivo SQLite, para testar a conexão

## Próximos passos (roadmap)

1. Índice Trie por prefixo no cache de metadados (escala para milhares de colunas)
2. Cofre de credenciais do SO para as senhas (Windows Credential Manager)
3. Mais bancos (SQL Server, Oracle)
4. Backup/restore para PostgreSQL (`pg_dump`/`pg_restore`)
```
