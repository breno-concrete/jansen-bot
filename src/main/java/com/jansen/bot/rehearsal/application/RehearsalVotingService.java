package com.jansen.bot.rehearsal.application;

import com.jansen.bot.exception.EnsaioDoMesmoTipoAbertoException;
import com.jansen.bot.exception.EnsaioNaoEncontradoException;
import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.RegraDeQuorum;
import com.jansen.bot.rehearsal.domain.RelatorioVotacao;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.domain.Voto;
import com.jansen.bot.rehearsal.ports.ClockPort;
import com.jansen.bot.rehearsal.ports.IntegranteRepositoryPort;
import com.jansen.bot.rehearsal.ports.LeaderPolicyPort;
import com.jansen.bot.rehearsal.ports.NotificationPort;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import com.jansen.bot.util.PhoneUtils;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Casos de uso da votação de ensaio (contracts/rehearsal-ports.md). Sem anotações Spring: o
 * bean é registrado quando o {@code ActionDispatcher} passar a usá-lo (T023).
 */
public class RehearsalVotingService {

    private final RehearsalRepositoryPort repositorio;
    private final NotificationPort notificacao;
    private final ClockPort relogio;
    private final LeaderPolicyPort politicaDeLider;
    private final IntegranteRepositoryPort integrantes;
    private final RegraDeQuorum regraDeQuorum = new RegraDeQuorum();

    public RehearsalVotingService(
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

    /** FR-001, FR-003, FR-018, FR-019. */
    public Ensaio criarEnsaio(String telefoneSolicitante, TipoEnsaio tipo, String dataHora, String local) {
        if (!politicaDeLider.isLider(telefoneSolicitante)) {
            throw new NaoAutorizadoException("Só a líder pode criar um ensaio.");
        }

        // FR-027: um ensaio por tipo em votação
        repositorio.buscarComVotacaoAberta().stream()
                .filter(aberto -> aberto.tipo() == tipo)
                .findFirst()
                .ifPresent(aberto -> {
                    throw new EnsaioDoMesmoTipoAbertoException(tipo.name().toLowerCase(), aberto.dataHora());
                });

        Ensaio ensaio = Ensaio.criar(tipo, dataHora, local, relogio.agora());
        repositorio.salvar(ensaio);

        String solicitante = PhoneUtils.normalize(telefoneSolicitante);
        List<String> destinatarios = integrantes.buscarTelefonesElegiveis(tipo).stream()
                .filter(telefone -> !PhoneUtils.normalize(telefone).equals(solicitante))
                .toList();
        notificacao.notificarTodos(destinatarios, mensagemDePedidoDeConfirmacao(ensaio));

        return ensaio;
    }

    /** FR-005: grava o voto no Ensaio, persiste e confirma a resposta a quem votou. */
    public void registrarVoto(String ensaioId, String telefoneIntegrante, Voto.Escolha escolha) {
        Ensaio ensaio = repositorio.buscarPorId(ensaioId).orElseThrow(() -> new EnsaioNaoEncontradoException(ensaioId));

        // FR-016: votação encerrada descarta o voto, sem confirmação nem novo relatório
        if (!ensaio.registrarVoto(PhoneUtils.normalize(telefoneIntegrante), escolha, relogio.agora())) {
            return;
        }
        confirmarEEncerrarSeTodosVotaram(ensaio, telefoneIntegrante, escolha);
    }

    public void registrarVoto(String telefoneIntegrante, Voto.Escolha escolha, TipoEnsaio tipoInformado) {

        // FR-020: a líder nunca vota (a porta recebe o telefone como veio)
        if (politicaDeLider.isLider(telefoneIntegrante)) {
            return;
        }

        String telefone = PhoneUtils.normalize(telefoneIntegrante);

        // o cadastro vem do Sheets (quota): consulta uma vez por tipo, não uma vez por ensaio aberto
        Map<TipoEnsaio, Boolean> convocadoPorTipo = new EnumMap<>(TipoEnsaio.class);
        List<Ensaio> pendentes = repositorio.buscarComVotacaoAberta().stream()
                .filter(ensaio -> convocadoPorTipo.computeIfAbsent(ensaio.tipo(), tipo -> isConvocado(telefone, tipo)))
                .toList();

        // 0 pendentes: FR-020, ignora em silêncio.
        if (pendentes.isEmpty()) {
            return;
        }
        // 2+ pendentes: FR-021/FR-022 (desempate pelo tipoInformado)
        if (pendentes.size() >= 2) {
            List<Ensaio> filtrados = pendentes.stream()
                    .filter(ensaio -> ensaio.tipo() == tipoInformado)
                    .toList();
            if (filtrados.isEmpty()) {
                notificacao.notificarIntegrante(telefoneIntegrante, mensagemPedindoOTipo(pendentes));
                return;
            } else {
                pendentes = filtrados;
            }
        }

        Ensaio ensaio = pendentes.get(0);
        ensaio.registrarVoto(telefone, escolha, relogio.agora());
        confirmarEEncerrarSeTodosVotaram(ensaio, telefoneIntegrante, escolha);
    }

    /** FR-005, FR-006, FR-010: persiste o voto, confirma a quem votou e, se foi o último, envia o relatório. */
    private void confirmarEEncerrarSeTodosVotaram(Ensaio ensaio, String telefoneIntegrante, Voto.Escolha escolha) {
        Set<String> elegiveis = elegiveisSemLider(ensaio.tipo());
        boolean encerrou = ensaio.encerrarSeTodosVotaram(elegiveis);
        RelatorioVotacao relatorio = encerrou ? ensaio.gerarRelatorio(regraDeQuorum, elegiveis) : null;
        boolean confirmou = relatorio != null && ensaio.confirmarSeAtingiuQuorum(relatorio);
        repositorio.salvar(ensaio);

        notificacao.notificarIntegrante(telefoneIntegrante, mensagemDeConfirmacaoDoVoto(escolha));
        if (relatorio != null) {
            notificarEncerramento(ensaio, relatorio, confirmou);
        }
    }

    /** FR-004: relatório à líder e, se o quórum confirmou o ensaio, aviso aos convocados. */
    private void notificarEncerramento(Ensaio ensaio, RelatorioVotacao relatorio, boolean confirmou) {
        notificacao.notificarLider(mensagemDeRelatorio(ensaio, relatorio));
        if (confirmou) {
            notificacao.notificarTodos(telefonesSemLider(ensaio.tipo()), mensagemDeEnsaioConfirmado(ensaio));
        }
    }

    private String mensagemDeEnsaioConfirmado(Ensaio ensaio) {
        return "*Ensaio " + ensaio.tipo().name().toLowerCase() + " confirmado*\n\n"
                + "Data e hora: " + ensaio.dataHora() + "\n"
                + "Local: " + ensaio.local() + "\n\n"
                + "A votação atingiu 50% de confirmação: o ensaio vai acontecer.";
    }

    /** FR-018: cadastro vigente, restrito ao tipo e sem a líder. */
    private Set<String> elegiveisSemLider(TipoEnsaio tipo) {
        return telefonesSemLider(tipo).stream().map(PhoneUtils::normalize).collect(Collectors.toSet());
    }

    private List<String> telefonesSemLider(TipoEnsaio tipo) {
        return integrantes.buscarTelefonesElegiveis(tipo).stream()
                .filter(telefone -> !politicaDeLider.isLider(telefone))
                .toList();
    }

    /** FR-010, FR-011, FR-012: texto aprovado pelo Breno em 2026-10-30. */
    private String mensagemDeRelatorio(Ensaio ensaio, RelatorioVotacao relatorio) {
        String mensagem = "*Relatório do ensaio " + ensaio.tipo().name().toLowerCase() + "*\n"
                + "Data e hora: " + ensaio.dataHora() + "\n"
                + "Local: " + ensaio.local() + "\n\n"
                + "Confirmados: " + relatorio.confirmados() + "\n"
                + "Recusaram: " + relatorio.recusados() + "\n"
                + "Não responderam: " + relatorio.naoRespondeu() + "\n"
                + "Presença: " + relatorio.percentualSim()
                + " (" + relatorio.confirmados() + " de " + relatorio.totalIntegrantesElegiveis() + ")";
        return relatorio.abaixoDoQuorum()
                ? mensagem + "\n\nA confirmação ficou abaixo de 50%. O ensaio vai acontecer mesmo assim?"
                : mensagem;
    }

    /**
     * FR-013, FR-014, FR-015, FR-017: remarca o ensaio criado por último, só do tipo informado se ele vier
     * (regra decidida pelo Breno em 2026-10-30), e avisa os elegíveis.
     */
    public Ensaio remarcar(String telefoneSolicitante, TipoEnsaio tipoInformado, String novaDataHora) {
        if (!politicaDeLider.isLider(telefoneSolicitante)) {
            throw new NaoAutorizadoException("Só a líder pode remarcar um ensaio.");
        }

        Ensaio ensaio = repositorio
                .buscarMaisRecente(tipoInformado)
                .orElseThrow(() -> new EnsaioNaoEncontradoException("mais recente do tipo " + tipoInformado));
        ensaio.remarcar(novaDataHora, relogio.agora());
        repositorio.salvar(ensaio);

        notificacao.notificarTodos(telefonesSemLider(ensaio.tipo()), mensagemDeRemarcacao(ensaio));
        return ensaio;
    }

    /** FR-014: deixa claro que foi remarcado e traz a nova data e hora. */
    private String mensagemDeRemarcacao(Ensaio ensaio) {
        String tipo = ensaio.tipo().name().toLowerCase();
        return "*Ensaio " + tipo + " REMARCADO*\n\n"
                + "Nova data e hora: " + ensaio.dataHora() + "\n"
                + "Local: " + ensaio.local() + "\n\n"
                + "A votação recomeçou e a resposta anterior não vale mais.\n"
                + "Você vai estar presente?\n"
                + "Responda *SIM* ou *NÃO* e o tipo do ensaio. Exemplo: *sim, " + tipo + "*.";
    }

    /** T054: "quem vai?" do ensaio criado por último, só do tipo informado se ele vier (mesma regra de remarcar). */
    public Optional<String> resumoDePresenca(TipoEnsaio tipoInformado) {
        return repositorio.buscarMaisRecente(tipoInformado).map(this::mensagemDePresenca);
    }

    private String mensagemDePresenca(Ensaio ensaio) {
        Map<String, Voto.Escolha> escolhas =
                ensaio.votos().stream().collect(Collectors.toMap(Voto::integranteId, Voto::escolha));
        List<String> confirmados = new ArrayList<>();
        List<String> recusados = new ArrayList<>();
        List<String> semResposta = new ArrayList<>();
        integrantes.buscarNomesElegiveis(ensaio.tipo()).forEach((telefone, nome) -> {
            if (politicaDeLider.isLider(telefone)) {
                return;
            }
            Voto.Escolha escolha = escolhas.get(PhoneUtils.normalize(telefone));
            if (escolha == Voto.Escolha.SIM) {
                confirmados.add(nome);
            } else if (escolha == Voto.Escolha.NAO) {
                recusados.add(nome);
            } else {
                semResposta.add(nome);
            }
        });
        return "*Presença no ensaio " + ensaio.tipo().name().toLowerCase() + "*\n"
                + "Data e hora: " + ensaio.dataHora() + "\n"
                + "Local: " + ensaio.local() + "\n\n"
                + listaDePresenca("Confirmados", confirmados) + "\n\n"
                + listaDePresenca("Não vão", recusados) + "\n\n"
                + listaDePresenca("Sem resposta", semResposta);
    }

    private String listaDePresenca(String titulo, List<String> nomes) {
        String linhas = nomes.isEmpty() ? "- ninguém" : "- " + String.join("\n- ", nomes);
        return "*" + titulo + " (" + nomes.size() + "):*\n" + linhas;
    }

    /** FR-007, FR-008, FR-009, FR-010: encerra as votações vencidas e lembra os pendentes das que estão acabando. */
    public void processarPrazos() {
        // o cadastro vem do Sheets (quota): consulta uma vez por tipo, não uma vez por ensaio aberto
        Map<TipoEnsaio, List<String>> telefonesPorTipo = new EnumMap<>(TipoEnsaio.class);
        for (Ensaio ensaio : repositorio.buscarComVotacaoAberta()) {
            List<String> telefones = telefonesPorTipo.computeIfAbsent(ensaio.tipo(), this::telefonesSemLider);
            processarPrazo(ensaio, telefones);
        }
    }

    private void processarPrazo(Ensaio ensaio, List<String> telefones) {
        Set<String> elegiveis = telefones.stream().map(PhoneUtils::normalize).collect(Collectors.toSet());
        Instant agora = relogio.agora();

        if (ensaio.encerrarPorPrazo(elegiveis, agora)) {
            RelatorioVotacao relatorio = ensaio.gerarRelatorio(regraDeQuorum, elegiveis);
            boolean confirmou = ensaio.confirmarSeAtingiuQuorum(relatorio);
            repositorio.salvar(ensaio);
            notificarEncerramento(ensaio, relatorio, confirmou);
            return;
        }

        List<String> pendentes = ensaio.registrarLembrete(elegiveis, agora);
        if (!pendentes.isEmpty()) {
            // grava antes de enviar: se o bot cair no meio, não repete o lembrete
            repositorio.salvar(ensaio);
            List<String> destinatarios = telefones.stream()
                    .filter(telefone -> pendentes.contains(PhoneUtils.normalize(telefone)))
                    .toList();
            notificacao.notificarTodos(destinatarios, mensagemDeLembrete(ensaio));
        }
    }

    private String mensagemDeLembrete(Ensaio ensaio) {
        String tipo = ensaio.tipo().name().toLowerCase();
        return "*Lembrete: ensaio " + tipo + "*\n"
                + "Data e hora: " + ensaio.dataHora() + "\n"
                + "Local: " + ensaio.local() + "\n\n"
                + "Falta 1 hora para encerrar a votação e ainda não recebi sua resposta.\n"
                + "Responda *SIM* ou *NÃO* e o tipo do ensaio. Exemplo: *sim, " + tipo + "*.";
    }

    /** FR-020: convocado para o tipo do ensaio. */
    private boolean isConvocado(String telefoneNormalizado, TipoEnsaio tipo) {
        return integrantes.buscarTelefonesElegiveis(tipo).stream()
                .map(PhoneUtils::normalize)
                .anyMatch(telefoneNormalizado::equals);
    }

    private String mensagemDeConfirmacaoDoVoto(Voto.Escolha escolha) {
        String resposta = escolha == Voto.Escolha.SIM ? "SIM" : "NÃO";
        return "Sua resposta *" + resposta + "* foi registrada.";
    }

    /** P-030: pede o tipo quando há mais de um ensaio pendente e o integrante não disse (ou errou) qual. */
    private String mensagemPedindoOTipo(List<Ensaio> pendentes) {
        String tipos = pendentes.stream()
                .map(ensaio -> ensaio.tipo().name().toLowerCase())
                .collect(Collectors.joining(", "));
        return "Você tem mais de um ensaio aberto. Responda *sim* ou *não* dizendo o tipo. "
                + "Exemplo: *sim, vocal*.\n"
                + "Ensaios abertos: " + tipos + ".";
    }

    private String mensagemDePedidoDeConfirmacao(Ensaio ensaio) {
        String tipo = ensaio.tipo().name().toLowerCase();
        return "*Ensaio " + tipo + " marcado*\n\n"
                + "Data e hora: " + ensaio.dataHora() + "\n"
                + "Local: " + ensaio.local() + "\n\n"
                + "Você vai estar presente?\n"
                + "Responda *SIM* ou *NÃO* e o tipo do ensaio. Exemplo: *sim, " + tipo + "*.";
    }
}
