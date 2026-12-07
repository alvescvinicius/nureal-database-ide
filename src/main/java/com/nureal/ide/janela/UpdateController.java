package com.nureal.ide.janela;

import java.awt.Component;
import java.awt.Desktop;
import java.io.IOException;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.Timer;

import com.nureal.ide.atualizacao.AppVersion;
import com.nureal.ide.atualizacao.GithubRelease;
import com.nureal.ide.atualizacao.ReleaseNotesDialog;
import com.nureal.ide.atualizacao.RepositorioDeReleasesPort;
import com.nureal.ide.atualizacao.UpdateBanner;
import com.nureal.ide.atualizacao.UpdateChecker;
import com.nureal.ide.atualizacao.UpdatePreferences;
import com.nureal.ide.compartilhado.concorrencia.Tarefas;
import com.nureal.ide.compartilhado.log.AppLogger;
import com.nureal.ide.compartilhado.ui.Avisos;

/**
 * Atualizacao automatica da janela principal: checagem ao abrir, checagem
 * manual pelo menu, a faixa "nova versao disponivel" no topo e seus botoes
 * (baixar, ver notas, ignorar, fechar). Saiu de {@code MainWindow} sem mudar
 * nada do comportamento — e um assunto inteiro que nao depende de nenhum
 * outro estado da janela.
 */
final class UpdateController {

    /** Atraso da checagem automatica: a janela aparece e pinta primeiro. */
    private static final int STARTUP_DELAY_MS = 2000;

    private final Component owner;
    private final RepositorioDeReleasesPort releasesRepository;
    private final UpdatePreferences preferences = new UpdatePreferences();
    /**
     * Faixa discreta no topo da janela (ver {@link UpdateBanner}) — construida
     * sempre, mas comeca invisivel; so aparece quando {@link #check} encontra
     * uma versao mais nova.
     */
    private final UpdateBanner banner;
    /** Ultimo release encontrado por {@link #check} — usado pelos botoes da faixa. */
    private GithubRelease latestReleaseFound;

    UpdateController(Component owner, RepositorioDeReleasesPort releasesRepository) {
        this.owner = owner;
        this.releasesRepository = releasesRepository;
        this.banner = new UpdateBanner(this::onInstall, this::onViewNotes, this::onSkip, this::onDismiss);
    }

    /** A faixa de atualizacao (vai no topo da janela, acima da barra de ferramentas). */
    JComponent banner() {
        return banner;
    }

    /** Reaplica as cores da faixa apos trocar o tema (ela tem fundo/borda proprios). */
    void refreshTheme() {
        banner.refreshTheme();
    }

    /**
     * Checagem AUTOMATICA pouco depois de abrir a janela. Pulada quando
     * {@link AppVersion#isDevBuild()} (rodando fora de um jar empacotado, sem
     * versao real para comparar) ou quando o usuario desligou a checagem
     * automatica nas preferencias.
     */
    void scheduleStartupCheck() {
        if (AppVersion.isDevBuild()) {
            return;
        }
        Timer delay = new Timer(STARTUP_DELAY_MS, e -> {
            try {
                if (preferences.load().autoCheckEnabled()) {
                    check(false);
                }
            } catch (IOException ex) {
                AppLogger.fine("Não foi possível ler preferências de atualização: " + ex.getMessage(), ex);
            }
        });
        delay.setRepeats(false);
        delay.start();
    }

    /** Checagem MANUAL (menu "Verificar atualizações..."): sempre da retorno ao usuario. */
    void checkNow() {
        check(true);
    }

    /**
     * Consulta o GitHub em segundo plano e mostra a faixa se houver versao
     * mais nova. {@code manual}: sempre mostra algum retorno (faixa, "voce ja
     * esta na versao mais recente" ou o erro) e ignora a versao "ignorada";
     * a automatica e silenciosa em falha (rede fora e o caso comum) e
     * respeita a versao ignorada.
     */
    private void check(boolean manual) {
        Tarefas.emSegundoPlano(new SwingWorker<GithubRelease, Void>() {
            @Override
            protected GithubRelease doInBackground() throws Exception {
                return releasesRepository.fetchLatestRelease();
            }

            @Override
            protected void done() {
                GithubRelease release;
                try {
                    release = get();
                } catch (Exception ex) {
                    AppLogger.fine("Checagem de atualização falhou: " + ex.getMessage(), ex);
                    if (manual) {
                        Avisos.mensagem(owner, "Não foi possível checar atualizações: " + Avisos.causaRaiz(ex),
                                "Verificar atualizações", JOptionPane.WARNING_MESSAGE);
                    }
                    return;
                }
                if (!UpdateChecker.isUpdateAvailable(release)) {
                    if (manual) {
                        Avisos.mensagem(owner, "Você já esta na versão mais recente (" + AppVersion.current() + ").",
                                "Verificar atualizações", JOptionPane.INFORMATION_MESSAGE);
                    }
                    return;
                }
                if (!manual && isSkipped(release)) {
                    return;
                }
                latestReleaseFound = release;
                banner.showUpdate(release);
            }
        });
    }

    /** {@code true} quando o usuario ja mandou "ignorar esta versao" para exatamente este release. */
    private boolean isSkipped(GithubRelease release) {
        try {
            String skipped = preferences.load().skippedVersion();
            return !skipped.isBlank() && skipped.equals(release.tagName());
        } catch (IOException ex) {
            return false;
        }
    }

    /**
     * "Baixar": abre a pagina do Release no navegador padrao. A atualizacao e
     * sempre manual — o usuario baixa e roda o instalador da plataforma dele.
     */
    private void onInstall() {
        if (latestReleaseFound == null) {
            return;
        }
        String url = latestReleaseFound.htmlUrl();
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(java.net.URI.create(url));
                return;
            }
        } catch (Exception ex) {
            AppLogger.fine("Não foi possível abrir o navegador para a página do release: " + ex.getMessage(), ex);
        }
        Avisos.mensagem(owner, "Não foi possível abrir o navegador automaticamente. Link: " + url,
                "Baixar atualização", JOptionPane.INFORMATION_MESSAGE);
    }

    private void onViewNotes() {
        if (latestReleaseFound != null) {
            ReleaseNotesDialog.open(owner, latestReleaseFound);
        }
    }

    /** "Ignorar esta versao": grava a tag e some com a faixa (so volta com um release NOVO). */
    private void onSkip() {
        if (latestReleaseFound != null) {
            try {
                preferences.save(preferences.load().withSkippedVersion(latestReleaseFound.tagName()));
            } catch (IOException ex) {
                AppLogger.fine("Não foi possível salvar a versão ignorada: " + ex.getMessage(), ex);
            }
        }
        banner.hideBanner();
    }

    /** "X": fecha so nesta sessao, sem gravar nada. */
    private void onDismiss() {
        banner.hideBanner();
    }
}
