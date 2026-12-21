package com.jansen.bot.rehearsal.application;

import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.ResultadoChegada;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.ports.ClockPort;
import com.jansen.bot.rehearsal.ports.IntegranteRepositoryPort;
import com.jansen.bot.rehearsal.ports.LeaderPolicyPort;
import com.jansen.bot.rehearsal.ports.NotificationPort;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import com.jansen.bot.util.PhoneUtils;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;

/**
 * Ciclo do ensaio depois da votação: decisão da líder, "vai ter" ou "não vai ter" (FR-001 a FR-005), e
 * chegada dos integrantes que confirmaram (FR-012 a FR-015). Sem anotações Spring.
 */
public class RehearsalLifecycleService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final RehearsalRepositoryPort repositorio;
    private final NotificationPort notificacao;
    private final ClockPort relogio;
    private final LeaderPolicyPort politicaDeLider;
    private final IntegranteRepositoryPort integrantes;

    /**
     * Uma chegada por vez: {@code salvar} regrava o ensaio inteiro, e duas chegadas simultâneas se
     * sobrescreveriam (P-036). ReentrantLock em vez de synchronized por causa das threads virtuais.
     */
    private final ReentrantLock travaDeChegada = new ReentrantLock();

    public RehearsalLifecycleService(
            RehearsalRepositoryPort repositorio,
            NotificationPort notificacao,
            ClockPort relogio,
            LeaderPolicyPort politicaDeLider,
            IntegranteRepositoryPort integrantes) {
        this.repositorio = repositorio;
        this.notificacao = notificacao;
        this.relogio = relogio;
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

    /**
     * FR-012 a FR-015: registra a chegada de quem confirmou presença num ensaio com a janela aberta e
     * devolve a resposta. Texto vazio quer dizer que o bot não responde (quem não é do cadastro).
     */
    public String registrarChegada(String telefone, @Nullable TipoEnsaio tipo) {
        if (politicaDeLider.isLider(telefone)) {
            return "A líder não registra chegada. Nada foi registrado.";
        }
        String integranteId = PhoneUtils.normalize(telefone);
        Instant agora = relogio.agora(); // antes da trava: a espera não pode atrasar o horário de ninguém
        List<Ensaio> naJanela;
        travaDeChegada.lock();
        try {
            naJanela = buscarNaJanela(tipo, agora);
            List<Ensaio> candidatos = naJanela.stream()
                    .filter(ensaio -> ensaio.votouSim(integranteId))
                    .toList();
            if (!candidatos.isEmpty()) {
                return registrarEntre(candidatos, integranteId, agora);
            }
        } finally {
            travaDeChegada.unlock();
        }
        // fora da trava: consulta o Sheets, que pode demorar
        return semCandidatos(integranteId, tipo, !naJanela.isEmpty());
    }

    /** Confirmados com a janela aberta, do que começa primeiro para o último (research D17). */
    private List<Ensaio> buscarNaJanela(@Nullable TipoEnsaio tipo, Instant agora) {
        return repositorio.buscarConfirmados().stream()
                .filter(ensaio -> tipo == null || ensaio.tipo() == tipo)
                .filter(ensaio -> ensaio.janelaDeChegadaAberta(agora))
                .sorted(Comparator.comparing(Ensaio::inicioEm))
                .toList();
    }

    private String registrarEntre(List<Ensaio> candidatos, String integranteId, Instant agora) {
        List<TipoEnsaio> tipos =
                candidatos.stream().map(Ensaio::tipo).distinct().toList();
        if (tipos.size() > 1) {
            return perguntaQualEnsaio(tipos);
        }
        return registrarNoPrimeiro(candidatos.get(0), integranteId, agora);
    }

    private String semCandidatos(String integranteId, @Nullable TipoEnsaio tipo, boolean haEnsaioNaJanela) {
        // o cadastro vem do Sheets: só é consultado aqui, quando precisa
        boolean doCadastro = integrantes.buscarTelefonesElegiveis(TipoEnsaio.GERAL).stream()
                .map(PhoneUtils::normalize)
                .anyMatch(integranteId::equals);
        if (!doCadastro) {
            return "";
        }
        if (haEnsaioNaJanela) {
            return "Só quem confirmou presença registra chegada. Sua chegada não foi registrada.";
        }
        String qual = tipo == null ? "" : " " + nome(tipo);
        return "Não há ensaio" + qual + " acontecendo agora. Sua chegada não foi registrada.";
    }

    private String perguntaQualEnsaio(List<TipoEnsaio> tipos) {
        List<String> nomes = tipos.stream().map(this::nome).toList();
        return "Há mais de um ensaio acontecendo agora: " + String.join(", ", nomes) + ".\n"
                + "Em qual você chegou? Responda com o tipo. Exemplo: *cheguei " + nomes.get(0) + "*.";
    }

    private String registrarNoPrimeiro(Ensaio ensaio, String integranteId, Instant agora) {
        ResultadoChegada resultado = ensaio.registrarChegada(integranteId, agora);
        if (resultado == ResultadoChegada.REGISTRADA) {
            repositorio.salvar(ensaio);
            return "Chegada registrada às " + hora(agora) + " no ensaio " + nome(ensaio.tipo()) + ".";
        }
        // JA_REGISTRADA: as outras respostas já foram filtradas antes de chegar aqui
        Instant primeira = ensaio.presencaDe(integranteId).orElseThrow().chegouEm();
        return "Sua chegada no ensaio " + nome(ensaio.tipo()) + " já estava registrada às " + hora(primeira) + ".";
    }

    private String nome(TipoEnsaio tipo) {
        return tipo.name().toLowerCase(Locale.ROOT);
    }

    private String hora(Instant instante) {
        return HORA.format(instante.atZone(FUSO));
    }
}
