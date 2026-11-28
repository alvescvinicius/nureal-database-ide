package com.nureal.ide.compartilhado.designsystem;

/**
 * Papel semantico de um icone: define a cor PADRAO aplicada por
 * {@link IconTheme#colorFor(IconType)}, seguindo a regra da marca (verde so
 * para acoes positivas, amarelo so para estados, vermelho so para erro; o
 * resto e neutro/estrutural).
 */
enum IconRole { NEUTRAL, POSITIVE, NEGATIVE }

/**
 * Catalogo de todos os icones da aplicacao, por CONCEITO — nunca por forma
 * especifica desenhada. Cada valor e renderizado por {@link Icons#get(IconType)}
 * (e variantes com tamanho/cor customizados) a partir de primitivas
 * geometricas simples (ver Icons.java). O codigo cliente nunca mais chama um
 * metodo de desenho especifico (como o antigo {@code Icons.play()}); sempre
 * pede o CONCEITO: {@code Icons.get(IconType.RUN)}.
 */
public enum IconType {

    // Acoes de arquivo/edicao genericas
    NEW(IconRole.NEUTRAL),
    SAVE(IconRole.NEUTRAL),
    EDIT(IconRole.NEUTRAL),
    DELETE(IconRole.NEGATIVE),
    COPY(IconRole.NEUTRAL),
    CLOSE(IconRole.NEUTRAL),
    FAVORITE(IconRole.NEUTRAL),

    // Execucao de SQL
    RUN(IconRole.POSITIVE),
    STOP(IconRole.NEGATIVE), // "Executar" vira "Parar" durante a execucao
    PLAN(IconRole.NEUTRAL), // plano de execucao (EXPLAIN)
    FORMAT(IconRole.NEUTRAL),
    SEARCH(IconRole.NEUTRAL),
    FILTER(IconRole.NEUTRAL),
    HISTORY(IconRole.NEUTRAL),
    EXPAND(IconRole.NEUTRAL),
    MORE(IconRole.NEUTRAL),

    // Objetos de banco de dados (arvore de objetos)
    DATABASE(IconRole.NEUTRAL),
    TABLE(IconRole.NEUTRAL),
    VIEW(IconRole.NEUTRAL),
    FUNCTION(IconRole.NEUTRAL),
    PROCEDURE(IconRole.NEUTRAL),
    TRIGGER(IconRole.NEUTRAL),
    FOREIGN_KEY(IconRole.NEUTRAL),

    // Dados / IO
    EXPORT(IconRole.NEUTRAL),
    BACKUP(IconRole.NEUTRAL),

    // Ferramentas de servidor (sidebar unificada)
    USERS(IconRole.NEUTRAL),

    // Sistema / feedback
    SETTINGS(IconRole.NEUTRAL),
    INFO(IconRole.NEUTRAL),
    ERROR(IconRole.NEGATIVE),
    REFRESH(IconRole.NEUTRAL),

    // Conexao
    CONNECTION(IconRole.POSITIVE),
    DISCONNECT(IconRole.NEGATIVE),
    STATUS_DOT(IconRole.NEUTRAL), // cor sempre informada pelo chamador (vermelho/amarelo/verde dinamico)
    SWAP(IconRole.NEUTRAL), // troca rapida entre conexoes ativas (ver ConnectionStatusCard)

    // Layout / navegacao da janela
    PANEL_LEFT(IconRole.NEUTRAL),
    DOCK(IconRole.NEUTRAL), // painel lateral acoplado (ver SidePanelHost)
    FLOAT(IconRole.NEUTRAL), // painel lateral flutuante sobre o editor
    OPEN_WINDOW(IconRole.NEUTRAL), // painel lateral em janela separada
    TOOLS(IconRole.NEUTRAL), // menu "Ferramentas" do rail
    PANEL_BOTTOM(IconRole.NEUTRAL),
    CHEVRON_LEFT(IconRole.NEUTRAL),
    CHEVRON_RIGHT(IconRole.NEUTRAL),
    THEME_LIGHT(IconRole.NEUTRAL),
    THEME_DARK(IconRole.NEUTRAL),

    // Ordenacao do cabecalho da grade (ver ColumnHeaderRenderer) — cor sempre
    // informada pelo chamador (GridTheme.SORT_INDICATOR_ACTIVE/INACTIVE,
    // dinamico conforme a coluna esta ordenada ou nao). Antes eram glifos de
    // texto Unicode ("▲"/"▼") direto num JLabel, unico lugar do app que
    // desenhava um indicador sem passar pelo catalogo de icones.
    SORT_ASCENDING(IconRole.NEUTRAL),
    SORT_DESCENDING(IconRole.NEUTRAL);

    private final IconRole role;

    IconType(IconRole role) {
        this.role = role;
    }

    IconRole role() {
        return role;
    }
}
