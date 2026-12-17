package com.jansen.bot.rehearsal.domain;

import com.jansen.bot.util.PhoneUtils;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Aggregate root da votação de ensaio (data-model.md § Ensaio).
 * Por enquanto só o estado inicial (FR-007); as transições entram nas tasks seguintes.
 */
public class Ensaio {

    /** Duração da votação a partir da criação (FR-007). */
    private static final Duration PRAZO_VOTACAO = Duration.ofHours(24);

    /** Antecedência do lembrete em relação ao fim do prazo (FR-008). */
    private static final Duration ANTECEDENCIA_LEMBRETE = Duration.ofHours(1);

    public enum Status {
        VOTACAO_ABERTA,
        ENCERRADA
    }

    public enum DecisaoFinal {
        PENDENTE,
        CONFIRMADO,
        CANCELADO
    }

    /** Uma remarcação: novo dataHora + timestamp (data-model.md). */
    public record Remarcacao(String dataHora, Instant remarcadoEm) {}

    private final String id;
    private final TipoEnsaio tipo;
    private String dataHora;
    private final String local;
    private final Instant criadoEm;
    private Instant prazoVotacaoEm;
    private Status status;
    /** Quando o lembrete de 1h antes do prazo foi enviado; null se ainda não foi (FR-008). */
    private @Nullable Instant lembreteEnviadoEm;

    private DecisaoFinal decisaoFinal;
    private final List<Remarcacao> historicoRemarcacoes = new ArrayList<>();
    /** Um voto por integrante (chave: integranteId); um novo voto substitui o anterior. */
    private final Map<String, Voto> votos = new LinkedHashMap<>();

    private Ensaio(
            String id,
            TipoEnsaio tipo,
            String dataHora,
            String local,
            Instant criadoEm,
            Instant prazoVotacaoEm,
            Status status,
            DecisaoFinal decisaoFinal,
            List<Remarcacao> historicoRemarcacoes,
            List<Voto> votos,
            @Nullable Instant lembreteEnviadoEm) {
        this.lembreteEnviadoEm = lembreteEnviadoEm;
        this.id = id;
        this.tipo = Objects.requireNonNull(tipo, "tipo do ensaio é obrigatório (FR-019)");
        this.dataHora = dataHora;
        this.local = local;
        this.criadoEm = criadoEm;
        this.prazoVotacaoEm = prazoVotacaoEm;
        this.status = status;
        this.decisaoFinal = decisaoFinal;
        this.historicoRemarcacoes.addAll(historicoRemarcacoes);
        votos.forEach(voto -> this.votos.put(voto.integranteId(), voto));
    }

    public static Ensaio criar(TipoEnsaio tipo, String dataHora, @Nullable String local, Instant criadoEm) {
        return new Ensaio(
                PhoneUtils.generateId(),
                tipo,
                dataHora,
                local != null ? local : "A definir",
                criadoEm,
                criadoEm.plus(PRAZO_VOTACAO),
                Status.VOTACAO_ABERTA,
                DecisaoFinal.PENDENTE,
                List.of(),
                List.of(),
                null);
    }

    /** Reconstrói um Ensaio já existente (ex.: lido da persistência), sem aplicar regras de criação. */
    public static Ensaio reconstituir(
            String id,
            TipoEnsaio tipo,
            String dataHora,
            String local,
            Instant criadoEm,
            Instant prazoVotacaoEm,
            Status status,
            DecisaoFinal decisaoFinal,
            List<Remarcacao> historicoRemarcacoes,
            List<Voto> votos) {
        return reconstituir(
                id,
                tipo,
                dataHora,
                local,
                criadoEm,
                prazoVotacaoEm,
                status,
                decisaoFinal,
                historicoRemarcacoes,
                votos,
                null);
    }

    /** Reconstrói um Ensaio já existente, incluindo quando o lembrete foi enviado (FR-008). */
    public static Ensaio reconstituir(
            String id,
            TipoEnsaio tipo,
            String dataHora,
            String local,
            Instant criadoEm,
            Instant prazoVotacaoEm,
            Status status,
            DecisaoFinal decisaoFinal,
            List<Remarcacao> historicoRemarcacoes,
            List<Voto> votos,
            @Nullable Instant lembreteEnviadoEm) {
        return new Ensaio(
                id,
                tipo,
                dataHora,
                local,
                criadoEm,
                prazoVotacaoEm,
                status,
                decisaoFinal,
                historicoRemarcacoes,
                votos,
                lembreteEnviadoEm);
    }

    /**
     * Registra o voto do integrante; se ele já votou, a nova resposta substitui a anterior.
     * FR-016: com a votação encerrada o voto é descartado e o retorno é {@code false}.
     */
    public boolean registrarVoto(String integranteId, Voto.Escolha escolha, Instant respondidoEm) {
        if (status == Status.ENCERRADA) {
            return false;
        }
        votos.put(integranteId, new Voto(integranteId, id, escolha, respondidoEm));
        return true;
    }

    /** FR-006: encerra quando todos os elegíveis votaram; {@code true} só na transição para ENCERRADA. */
    public boolean encerrarSeTodosVotaram(Set<String> elegiveis) {
        if (status == Status.ENCERRADA || !votos.keySet().containsAll(elegiveis)) {
            return false;
        }
        status = Status.ENCERRADA;
        return true;
    }

    /**
     * FR-013, FR-014, FR-017: nova rodada, com a votação aberta ou encerrada. Zera votos, lembrete e
     * decisão, troca a data, reconta o prazo a partir de agora e registra no histórico. O id continua o mesmo.
     */
    public void remarcar(String novaDataHora, Instant agora) {
        dataHora = novaDataHora;
        prazoVotacaoEm = agora.plus(PRAZO_VOTACAO);
        status = Status.VOTACAO_ABERTA;
        decisaoFinal = DecisaoFinal.PENDENTE;
        lembreteEnviadoEm = null;
        votos.clear();
        historicoRemarcacoes.add(new Remarcacao(novaDataHora, agora));
    }

    /**
     * FR-008: a partir de 1h antes do prazo, devolve quem ainda não votou e marca o lembrete como
     * enviado. Devolve vazio fora da janela ou se o lembrete já saiu.
     */
    public List<String> registrarLembrete(Set<String> elegiveis, Instant agora) {
        boolean naJanela =
                !agora.isBefore(prazoVotacaoEm.minus(ANTECEDENCIA_LEMBRETE)) && agora.isBefore(prazoVotacaoEm);
        if (status == Status.ENCERRADA || lembreteEnviadoEm != null || !naJanela) {
            return List.of();
        }
        lembreteEnviadoEm = agora;
        return elegiveis.stream()
                .filter(elegivel -> !votos.containsKey(elegivel))
                .toList();
    }

    /** FR-007, FR-009: no prazo, encerra e marca cada elegível sem voto como NAO_RESPONDEU. */
    public boolean encerrarPorPrazo(Set<String> elegiveis, Instant agora) {
        if (status == Status.ENCERRADA || agora.isBefore(prazoVotacaoEm)) {
            return false;
        }
        elegiveis.stream()
                .filter(elegivel -> !votos.containsKey(elegivel))
                .forEach(elegivel -> votos.put(elegivel, new Voto(elegivel, id, Voto.Escolha.NAO_RESPONDEU, null)));
        status = Status.ENCERRADA;
        return true;
    }

    /**
     * FR-010/FR-018: contagens só sobre os elegíveis do cadastro vigente. Elegível sem voto conta
     * como "não respondeu"; voto de quem saiu do cadastro fica de fora.
     */
    public RelatorioVotacao gerarRelatorio(RegraDeQuorum regra, Set<String> elegiveis) {
        int confirmados = contarVotos(elegiveis, Voto.Escolha.SIM);
        int recusados = contarVotos(elegiveis, Voto.Escolha.NAO);
        int naoRespondeu = elegiveis.size() - confirmados - recusados;
        return new RelatorioVotacao(
                id,
                elegiveis.size(),
                confirmados,
                recusados,
                naoRespondeu,
                regra.abaixoDoQuorum(confirmados, elegiveis.size()));
    }

    private int contarVotos(Set<String> elegiveis, Voto.Escolha escolha) {
        return (int) votos.values().stream()
                .filter(voto -> elegiveis.contains(voto.integranteId()))
                .filter(voto -> voto.escolha() == escolha)
                .count();
    }

    public String id() {
        return id;
    }

    public TipoEnsaio tipo() {
        return tipo;
    }

    public String dataHora() {
        return dataHora;
    }

    public String local() {
        return local;
    }

    public Instant criadoEm() {
        return criadoEm;
    }

    public Instant prazoVotacaoEm() {
        return prazoVotacaoEm;
    }

    public Status status() {
        return status;
    }

    public @Nullable Instant lembreteEnviadoEm() {
        return lembreteEnviadoEm;
    }

    public DecisaoFinal decisaoFinal() {
        return decisaoFinal;
    }

    public List<Remarcacao> historicoRemarcacoes() {
        return Collections.unmodifiableList(historicoRemarcacoes);
    }

    public List<Voto> votos() {
        return List.copyOf(votos.values());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Ensaio other)) return false;
        return id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
