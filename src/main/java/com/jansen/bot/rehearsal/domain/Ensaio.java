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
import java.util.Optional;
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

    /** Quanto antes do horário marcado a janela de chegada abre (FR-013). */
    private static final Duration ANTECEDENCIA_CHEGADA = Duration.ofMinutes(30);

    /** Sem "acabou", o ensaio termina este tempo depois do horário marcado (FR-018). */
    private static final Duration DURACAO_MAXIMA = Duration.ofHours(3);

    public enum Status {
        VOTACAO_ABERTA,
        ENCERRADA
    }

    public enum DecisaoFinal {
        PENDENTE,
        CONFIRMADO,
        CANCELADO,
        REALIZADO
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
    /** Instante do ensaio, calculado de dataHora (research D7); null em ensaio antigo com texto livre. */
    private @Nullable Instant inicioEm;
    /** Quando o ensaio virou REALIZADO (FR-017/FR-018). */
    private @Nullable Instant encerradoEm;
    /** Lembretes antes do ensaio (FR-010/FR-011); null se ainda não saíram. */
    private @Nullable Instant lembrete24hEnviadoEm;

    private @Nullable Instant lembrete2hEnviadoEm;
    /** Uma presença por integrante (chave: integranteId). */
    private final Map<String, Presenca> presencas = new LinkedHashMap<>();

    private final List<Remarcacao> historicoRemarcacoes = new ArrayList<>();
    /** Um voto por integrante (chave: integranteId); um novo voto substitui o anterior. */
    private final Map<String, Voto> votos = new LinkedHashMap<>();

    private Ensaio(Reconstituicao r) {
        this.id = r.id;
        this.tipo = Objects.requireNonNull(r.tipo, "tipo do ensaio é obrigatório (FR-019)");
        this.dataHora = r.dataHora;
        this.local = r.local;
        this.criadoEm = r.criadoEm;
        this.prazoVotacaoEm = r.prazoVotacaoEm;
        this.status = r.status;
        this.decisaoFinal = r.decisaoFinal;
        this.lembreteEnviadoEm = r.lembreteEnviadoEm;
        this.inicioEm = r.inicioEm;
        this.encerradoEm = r.encerradoEm;
        this.lembrete24hEnviadoEm = r.lembrete24hEnviadoEm;
        this.lembrete2hEnviadoEm = r.lembrete2hEnviadoEm;
        this.historicoRemarcacoes.addAll(r.historicoRemarcacoes);
        r.votos.forEach(voto -> this.votos.put(voto.integranteId(), voto));
        r.presencas.forEach(presenca -> this.presencas.put(presenca.integranteId(), presenca));
    }

    /** FR-002 da spec-001: a data e hora precisa ser entendida, senão lança {@code DataHoraInvalidaException}. */
    public static Ensaio criar(TipoEnsaio tipo, String dataHora, @Nullable String local, Instant criadoEm) {
        DataHoraDoEnsaio data = DataHoraDoEnsaio.de(dataHora);
        return reconstituicao(
                        PhoneUtils.generateId(),
                        tipo,
                        data.texto(),
                        local != null ? local : "A definir",
                        criadoEm,
                        criadoEm.plus(PRAZO_VOTACAO),
                        Status.VOTACAO_ABERTA,
                        DecisaoFinal.PENDENTE)
                .inicioEm(data.instante())
                .build();
    }

    /**
     * Começa a reconstituição de um Ensaio já existente (ex.: lido da persistência), sem aplicar regras
     * de criação; os campos opcionais entram pelos setters encadeados e {@code build()} fecha.
     */
    public static Reconstituicao reconstituicao(
            String id,
            TipoEnsaio tipo,
            String dataHora,
            String local,
            Instant criadoEm,
            Instant prazoVotacaoEm,
            Status status,
            DecisaoFinal decisaoFinal) {
        return new Reconstituicao(id, tipo, dataHora, local, criadoEm, prazoVotacaoEm, status, decisaoFinal);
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
        return reconstituicao(id, tipo, dataHora, local, criadoEm, prazoVotacaoEm, status, decisaoFinal)
                .historicoRemarcacoes(historicoRemarcacoes)
                .votos(votos)
                .lembreteEnviadoEm(lembreteEnviadoEm)
                .build();
    }

    /** Montagem passo a passo de um Ensaio já existente: só os campos obrigatórios vêm no início. */
    public static final class Reconstituicao {
        private final String id;
        private final TipoEnsaio tipo;
        private final String dataHora;
        private final String local;
        private final Instant criadoEm;
        private final Instant prazoVotacaoEm;
        private final Status status;
        private final DecisaoFinal decisaoFinal;
        private List<Remarcacao> historicoRemarcacoes = List.of();
        private List<Voto> votos = List.of();
        private List<Presenca> presencas = List.of();
        private @Nullable Instant lembreteEnviadoEm;
        private @Nullable Instant inicioEm;
        private @Nullable Instant encerradoEm;
        private @Nullable Instant lembrete24hEnviadoEm;
        private @Nullable Instant lembrete2hEnviadoEm;

        private Reconstituicao(
                String id,
                TipoEnsaio tipo,
                String dataHora,
                String local,
                Instant criadoEm,
                Instant prazoVotacaoEm,
                Status status,
                DecisaoFinal decisaoFinal) {
            this.id = id;
            this.tipo = tipo;
            this.dataHora = dataHora;
            this.local = local;
            this.criadoEm = criadoEm;
            this.prazoVotacaoEm = prazoVotacaoEm;
            this.status = status;
            this.decisaoFinal = decisaoFinal;
        }

        public Reconstituicao historicoRemarcacoes(List<Remarcacao> historicoRemarcacoes) {
            this.historicoRemarcacoes = historicoRemarcacoes;
            return this;
        }

        public Reconstituicao votos(List<Voto> votos) {
            this.votos = votos;
            return this;
        }

        public Reconstituicao presencas(List<Presenca> presencas) {
            this.presencas = presencas;
            return this;
        }

        public Reconstituicao lembreteEnviadoEm(@Nullable Instant lembreteEnviadoEm) {
            this.lembreteEnviadoEm = lembreteEnviadoEm;
            return this;
        }

        public Reconstituicao inicioEm(@Nullable Instant inicioEm) {
            this.inicioEm = inicioEm;
            return this;
        }

        public Reconstituicao encerradoEm(@Nullable Instant encerradoEm) {
            this.encerradoEm = encerradoEm;
            return this;
        }

        public Reconstituicao lembrete24hEnviadoEm(@Nullable Instant lembrete24hEnviadoEm) {
            this.lembrete24hEnviadoEm = lembrete24hEnviadoEm;
            return this;
        }

        public Reconstituicao lembrete2hEnviadoEm(@Nullable Instant lembrete2hEnviadoEm) {
            this.lembrete2hEnviadoEm = lembrete2hEnviadoEm;
            return this;
        }

        public Ensaio build() {
            return new Ensaio(this);
        }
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

    /**
     * FR-006, FR-009: voto com motivo opcional. "Não" sem motivo (null ou em branco) fica aguardando o
     * motivo; "sim" ignora o motivo. Votação encerrada devolve {@code false} (FR-016).
     */
    public boolean registrarVoto(
            String integranteId, Voto.Escolha escolha, Instant respondidoEm, @Nullable String motivo) {
        if (status == Status.ENCERRADA) {
            return false;
        }
        String texto = motivo == null ? "" : motivo.strip();
        Voto voto;
        if (escolha != Voto.Escolha.NAO) {
            voto = new Voto(integranteId, id, escolha, respondidoEm);
        } else if (texto.isEmpty()) {
            voto = new Voto(integranteId, id, escolha, respondidoEm, null, true);
        } else {
            voto = new Voto(integranteId, id, escolha, respondidoEm, texto, false);
        }
        votos.put(integranteId, voto);
        return true;
    }

    /**
     * FR-009: grava o motivo de um "não" que estava aguardando. Devolve {@code false} se a votação
     * acabou, se o integrante não votou ou se o voto dele não pedia motivo.
     */
    public boolean registrarMotivo(String integranteId, String texto) {
        Voto voto = votos.get(integranteId);
        if (status == Status.ENCERRADA || voto == null || !voto.aguardandoMotivo()) {
            return false;
        }
        votos.put(integranteId, new Voto(integranteId, id, voto.escolha(), voto.respondidoEm(), texto.strip(), false));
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
        DataHoraDoEnsaio data = DataHoraDoEnsaio.de(novaDataHora); // valida antes de mexer em qualquer campo
        dataHora = data.texto();
        inicioEm = data.instante();
        lembrete24hEnviadoEm = null;
        lembrete2hEnviadoEm = null;
        prazoVotacaoEm = agora.plus(PRAZO_VOTACAO);
        status = Status.VOTACAO_ABERTA;
        decisaoFinal = DecisaoFinal.PENDENTE;
        lembreteEnviadoEm = null;
        votos.clear();
        presencas.clear(); // a janela de chegada passa a valer para a nova data
        historicoRemarcacoes.add(new Remarcacao(data.texto(), agora));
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

    /** FR-004: no encerramento da votação, 50% ou mais de "sim" confirma o ensaio ainda pendente. */
    public boolean confirmarSeAtingiuQuorum(RelatorioVotacao relatorio) {
        if (decisaoFinal != DecisaoFinal.PENDENTE || relatorio.abaixoDoQuorum()) {
            return false;
        }
        decisaoFinal = DecisaoFinal.CONFIRMADO;
        return true;
    }

    /**
     * FR-001–FR-003: resposta da líder. "Vai ter" confirma um ensaio pendente; "não vai ter" cancela um
     * pendente ou confirmado (FR-004: ela pode cancelar depois). Devolve {@code true} só quando muda.
     */
    public boolean decidir(boolean vaiTer) {
        if (!vaiTer) {
            return cancelar();
        }
        if (decisaoFinal != DecisaoFinal.PENDENTE) {
            return false;
        }
        decisaoFinal = DecisaoFinal.CONFIRMADO;
        return true;
    }

    /** FR-019: cancela um ensaio pendente ou confirmado e fecha a votação; CANCELADO e REALIZADO são finais. */
    public boolean cancelar() {
        if (decisaoFinal == DecisaoFinal.CANCELADO || decisaoFinal == DecisaoFinal.REALIZADO) {
            return false;
        }
        decisaoFinal = DecisaoFinal.CANCELADO;
        status = Status.ENCERRADA;
        return true;
    }

    /**
     * FR-013: de 30 min antes do horário marcado até o encerramento. Sem "acabou", o encerramento é 3h
     * depois do início (FR-018), mesmo que o agendador ainda não tenha rodado.
     */
    public boolean janelaDeChegadaAberta(Instant agora) {
        if (decisaoFinal != DecisaoFinal.CONFIRMADO || inicioEm == null) {
            return false;
        }
        return !agora.isBefore(inicioEm.minus(ANTECEDENCIA_CHEGADA)) && agora.isBefore(inicioEm.plus(DURACAO_MAXIMA));
    }

    /** FR-012 a FR-015: registra a chegada de quem votou SIM, dentro da janela; a primeira é a que vale. */
    public ResultadoChegada registrarChegada(String integranteId, Instant agora) {
        if (!janelaDeChegadaAberta(agora)) {
            return ResultadoChegada.FORA_DA_JANELA;
        }
        if (!votouSim(integranteId)) {
            return ResultadoChegada.NAO_CONFIRMOU;
        }
        if (presencas.containsKey(integranteId)) {
            return ResultadoChegada.JA_REGISTRADA;
        }
        presencas.put(integranteId, new Presenca(integranteId, agora));
        return ResultadoChegada.REGISTRADA;
    }

    public boolean votouSim(String integranteId) {
        Voto voto = votos.get(integranteId);
        return voto != null && voto.escolha() == Voto.Escolha.SIM;
    }

    public Optional<Presenca> presencaDe(String integranteId) {
        return Optional.ofNullable(presencas.get(integranteId));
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
                regra.abaixoDoQuorum(confirmados, elegiveis.size()),
                motivosDoNao(elegiveis));
    }

    /** FR-007: cada "não" de elegível, com o motivo ou null se não informou. */
    private List<MotivoDoNao> motivosDoNao(Set<String> elegiveis) {
        return votos.values().stream()
                .filter(voto -> elegiveis.contains(voto.integranteId()))
                .filter(voto -> voto.escolha() == Voto.Escolha.NAO)
                .map(voto -> new MotivoDoNao(voto.integranteId(), voto.motivo()))
                .toList();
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

    public @Nullable Instant inicioEm() {
        return inicioEm;
    }

    public @Nullable Instant encerradoEm() {
        return encerradoEm;
    }

    public @Nullable Instant lembrete24hEnviadoEm() {
        return lembrete24hEnviadoEm;
    }

    public @Nullable Instant lembrete2hEnviadoEm() {
        return lembrete2hEnviadoEm;
    }

    public List<Presenca> presencas() {
        return List.copyOf(presencas.values());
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
