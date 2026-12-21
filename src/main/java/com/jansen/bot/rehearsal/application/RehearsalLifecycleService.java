package com.jansen.bot.rehearsal.application;

import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.ports.IntegranteRepositoryPort;
import com.jansen.bot.rehearsal.ports.LeaderPolicyPort;
import com.jansen.bot.rehearsal.ports.NotificationPort;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Decisão da líder sobre o ensaio: "vai ter" ou "não vai ter" (FR-001 a FR-005). Sem anotações Spring. */
public class RehearsalLifecycleService {

    private final RehearsalRepositoryPort repositorio;
    private final NotificationPort notificacao;
    private final LeaderPolicyPort politicaDeLider;
    private final IntegranteRepositoryPort integrantes;

    public RehearsalLifecycleService(
            RehearsalRepositoryPort repositorio,
            NotificationPort notificacao,
            LeaderPolicyPort politicaDeLider,
            IntegranteRepositoryPort integrantes) {
        this.repositorio = repositorio;
        this.notificacao = notificacao;
        this.politicaDeLider = politicaDeLider;
        this.integrantes = integrantes;
    }

    /** Aplica a decisão ao ensaio pendente mais recente (do tipo, se vier), avisa os convocados e devolve a resposta à líder. */
    public String decidir(String telefoneSolicitante, boolean vaiTer, @Nullable TipoEnsaio tipo) {
        if (!politicaDeLider.isLider(telefoneSolicitante)) {
            throw new NaoAutorizadoException("Só a líder pode confirmar ou cancelar um ensaio.");
        }

        Optional<Ensaio> pendente = repositorio.buscarMaisRecenteComDecisaoPendente(tipo);
        if (pendente.isEmpty()) {
            return respostaSemPendente(tipo);
        }

        Ensaio ensaio = pendente.get();
        ensaio.decidir(vaiTer);
        // grava antes de enviar: se o bot cair no meio, a decisão não se perde
        repositorio.salvar(ensaio);
        notificacao.notificarTodos(
                telefonesSemLider(ensaio.tipo()), vaiTer ? avisoDeMantido(ensaio) : avisoDeCancelado(ensaio));

        String nome = ensaio.tipo().name().toLowerCase();
        return "Ensaio " + nome + (vaiTer ? " confirmado" : " cancelado") + ". Avisei o pessoal.";
    }

    private String respostaSemPendente(@Nullable TipoEnsaio tipo) {
        Optional<Ensaio> recente = repositorio.buscarMaisRecente(tipo);
        if (recente.isPresent() && isFinal(recente.get())) {
            Ensaio ensaio = recente.get();
            return "O ensaio " + ensaio.tipo().name().toLowerCase() + " de " + ensaio.dataHora()
                    + " já está encerrado. Nada mudou.";
        }
        return "Não achei ensaio esperando a sua decisão.";
    }

    private boolean isFinal(Ensaio ensaio) {
        return ensaio.decisaoFinal() == Ensaio.DecisaoFinal.CANCELADO
                || ensaio.decisaoFinal() == Ensaio.DecisaoFinal.REALIZADO;
    }

    private List<String> telefonesSemLider(TipoEnsaio tipo) {
        return integrantes.buscarTelefonesElegiveis(tipo).stream()
                .filter(telefone -> !politicaDeLider.isLider(telefone))
                .toList();
    }

    private String avisoDeMantido(Ensaio ensaio) {
        return "*Ensaio " + ensaio.tipo().name().toLowerCase() + " mantido*\n\n"
                + dataELocal(ensaio) + "\n\n"
                + "A líder confirmou: o ensaio vai acontecer.";
    }

    private String avisoDeCancelado(Ensaio ensaio) {
        return "*Ensaio " + ensaio.tipo().name().toLowerCase() + " CANCELADO*\n\n"
                + dataELocal(ensaio) + "\n\n"
                + "A líder decidiu que o ensaio não vai acontecer.";
    }

    private String dataELocal(Ensaio ensaio) {
        return "Data e hora: " + ensaio.dataHora() + "\n" + "Local: " + ensaio.local();
    }
}
