package com.jansen.bot.rehearsal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jansen.bot.exception.DataHoraInvalidaException;
import com.jansen.bot.exception.EnsaioDoMesmoTipoAbertoException;
import com.jansen.bot.exception.EnsaioNaoEncontradoException;
import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.domain.Voto;
import com.jansen.bot.rehearsal.ports.ClockPort;
import com.jansen.bot.rehearsal.ports.IntegranteRepositoryPort;
import com.jansen.bot.rehearsal.ports.LeaderPolicyPort;
import com.jansen.bot.rehearsal.ports.NotificationPort;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import com.jansen.bot.util.PhoneUtils;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Fakes simples das portas, sem Mockito (quickstart.md § 3). */
class RehearsalVotingServiceTest {

    private static final String LIDER = "5511999990000";
    private static final String MEMBRO = "5511999991111";
    private static final String MEMBRO_2 = "5511999992222";
    // data-model.md: Voto.integranteId é o telefone normalizado
    private static final String MEMBRO_ID = PhoneUtils.normalize(MEMBRO);
    private static final Instant AGORA = Instant.parse("2026-09-20T10:00:00Z");

    private FakeRehearsalRepository repositorio;
    private FakeNotification notificacao;
    private FakeIntegrantes integrantes;
    private RehearsalVotingService service;

    @BeforeEach
    void setUp() {
        repositorio = new FakeRehearsalRepository();
        notificacao = new FakeNotification();
        integrantes = new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2);
        ClockPort relogio = () -> AGORA;
        LeaderPolicyPort politica = telefone -> Set.of(LIDER).contains(telefone);
        service = new RehearsalVotingService(repositorio, notificacao, relogio, politica, integrantes);
    }

    @Test
    @DisplayName("FR-001: criarEnsaio por quem não é líder lança NaoAutorizadoException e não persiste nem notifica")
    void criarEnsaio_solicitanteNaoLider_rejeitaSemPersistirNemNotificar() {
        assertThrows(
                NaoAutorizadoException.class,
                () -> service.criarEnsaio(MEMBRO, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X"));

        assertTrue(repositorio.salvos.isEmpty());
        assertTrue(notificacao.paraIntegrante.isEmpty());
        assertTrue(notificacao.paraTodos.isEmpty());
        assertTrue(notificacao.paraLider.isEmpty());
    }

    @Test
    @DisplayName("FR-001/FR-003: criarEnsaio pela líder cria o Ensaio com votação aberta e o persiste")
    void criarEnsaio_lider_criaEnsaioComVotacaoAbertaEPersiste() {
        Ensaio criado = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        assertEquals(Ensaio.Status.VOTACAO_ABERTA, criado.status());
        assertEquals("2026-09-25 19:00", criado.dataHora());
        assertEquals("Estúdio X", criado.local());
        assertEquals(AGORA, criado.criadoEm());
        assertEquals(1, repositorio.salvos.size());
        assertEquals(criado.id(), repositorio.salvos.get(0).id());
    }

    @Test
    @DisplayName("FR-003/FR-018: criarEnsaio notifica todos os integrantes elegíveis, exceto a líder que pediu")
    void criarEnsaio_lider_notificaTodosOsElegiveisMenosALider() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        assertEquals(1, notificacao.paraTodos.size());
        assertEquals(List.of(MEMBRO, MEMBRO_2), notificacao.paraTodos.get(0).telefones());
    }

    @Test
    @DisplayName("FR-003: a mensagem pede confirmação (sim/não) e cita a data e hora do ensaio")
    void criarEnsaio_mensagemPedeConfirmacaoDaDataHora() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        String mensagem = notificacao.paraTodos.get(0).mensagem().toLowerCase();
        assertTrue(mensagem.contains("2026-09-25 19:00"));
        assertTrue(mensagem.contains("sim"));
        assertTrue(mensagem.contains("não"));
    }

    @Test
    @DisplayName("FR-018: a líder é excluída mesmo quando o cadastro a traz com outra formatação de telefone")
    void criarEnsaio_excluiALiderComTelefoneFormatadoDiferente() {
        integrantes = new FakeIntegrantes("(11) 99999-0000", MEMBRO, MEMBRO_2);
        service = new RehearsalVotingService(
                repositorio, notificacao, () -> AGORA, telefone -> Set.of(LIDER).contains(telefone), integrantes);

        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        assertEquals(List.of(MEMBRO, MEMBRO_2), notificacao.paraTodos.get(0).telefones());
    }

    @Test
    @DisplayName("FR-019: criarEnsaio cria o Ensaio com o tipo pedido")
    void criarEnsaio_criaEnsaioComOTipoPedido() {
        Ensaio criado = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");

        assertEquals(TipoEnsaio.VOCAL, criado.tipo());
        assertEquals(TipoEnsaio.VOCAL, repositorio.salvos.get(0).tipo());
    }

    @Test
    @DisplayName("FR-003/FR-019: só os convocados do tipo do ensaio recebem o pedido de confirmação")
    void criarEnsaio_notificaSoOsConvocadosDoTipo() {
        integrantes = new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2).comTipo(TipoEnsaio.VOCAL, LIDER, MEMBRO_2);
        service = new RehearsalVotingService(
                repositorio, notificacao, () -> AGORA, telefone -> Set.of(LIDER).contains(telefone), integrantes);

        service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");

        assertEquals(List.of(MEMBRO_2), notificacao.paraTodos.get(0).telefones());
    }

    @Test
    @DisplayName("FR-003: a mensagem informa o tipo do ensaio e instrui o formato de resposta com o tipo")
    void criarEnsaio_mensagemInformaOTipoEInstruiOFormato() {
        for (TipoEnsaio tipo : TipoEnsaio.values()) {
            notificacao.paraTodos.clear();

            service.criarEnsaio(LIDER, tipo, "2026-09-25 19:00", "Estúdio X");

            String nome = tipo.name().toLowerCase();
            String mensagem = notificacao.paraTodos.get(0).mensagem().toLowerCase();
            assertTrue(mensagem.contains("ensaio " + nome), "deve informar o tipo: " + nome);
            assertTrue(mensagem.contains("sim, " + nome), "deve instruir o formato 'sim, " + nome + "'");
        }
    }

    @Test
    @DisplayName("FR-005/US1-2: registrarVoto com SIM grava o voto no Ensaio, persiste e confirma o 'sim' a quem votou")
    void registrarVoto_sim_gravaVotoEConfirmaAoIntegrante() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        service.registrarVoto(ensaio.id(), MEMBRO, Voto.Escolha.SIM);

        assertEquals(
                List.of(new Voto(MEMBRO_ID, ensaio.id(), Voto.Escolha.SIM, AGORA)),
                ultimoSalvo().votos());
        assertEquals(1, notificacao.paraIntegrante.size());
        assertTrue(notificacao.paraIntegrante.get(0).startsWith(MEMBRO));
        assertTrue(notificacao.paraIntegrante.get(0).toLowerCase().contains("sim"));
    }

    @Test
    @DisplayName("FR-005/US1-3: registrarVoto com NAO grava o voto no Ensaio, persiste e confirma o 'não' a quem votou")
    void registrarVoto_nao_gravaVotoEConfirmaAoIntegrante() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        service.registrarVoto(ensaio.id(), MEMBRO, Voto.Escolha.NAO);

        assertEquals(
                List.of(new Voto(MEMBRO_ID, ensaio.id(), Voto.Escolha.NAO, AGORA)),
                ultimoSalvo().votos());
        assertEquals(1, notificacao.paraIntegrante.size());
        assertTrue(notificacao.paraIntegrante.get(0).startsWith(MEMBRO));
        assertTrue(notificacao.paraIntegrante.get(0).toLowerCase().contains("não"));
    }

    @Test
    @DisplayName(
            "T022: registrarVoto de um ensaio inexistente lança EnsaioNaoEncontradoException, sem salvar nem notificar")
    void registrarVoto_ensaioInexistente_lancaExcecaoSemSalvarNemNotificar() {
        assertThrows(
                EnsaioNaoEncontradoException.class,
                () -> service.registrarVoto("nao-existe", MEMBRO, Voto.Escolha.SIM));

        assertTrue(repositorio.salvos.isEmpty());
        assertTrue(notificacao.paraIntegrante.isEmpty());
    }

    @Test
    @DisplayName(
            "T022: o mesmo integrante votando de novo substitui o voto anterior e a nova resposta também é confirmada")
    void registrarVoto_repetido_substituiOVotoAnterior() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        service.registrarVoto(ensaio.id(), MEMBRO, Voto.Escolha.SIM);
        service.registrarVoto(ensaio.id(), MEMBRO, Voto.Escolha.NAO);

        assertEquals(
                List.of(new Voto(MEMBRO_ID, ensaio.id(), Voto.Escolha.NAO, AGORA)),
                ultimoSalvo().votos());
        assertEquals(2, notificacao.paraIntegrante.size());
    }

    @Test
    @DisplayName("data-model.md: o voto é gravado com o telefone normalizado, mesmo que chegue formatado")
    void registrarVoto_normalizaOTelefoneDoIntegrante() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        service.registrarVoto(ensaio.id(), "(11) 99999-1111", Voto.Escolha.SIM);

        assertEquals(MEMBRO_ID, ultimoSalvo().votos().get(0).integranteId());
    }

    @Test
    @DisplayName(
            "FR-022/T022E: com um único ensaio pendente, o voto do convocado vale para ele sem precisar dizer o tipo")
    void registrarVoto_umUnicoEnsaioPendente_gravaOVotoNele() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        assertEquals(
                List.of(new Voto(MEMBRO_ID, ensaio.id(), Voto.Escolha.SIM, AGORA)),
                ultimoSalvo().votos());
        assertEquals(1, notificacao.paraIntegrante.size());
        assertTrue(notificacao.paraIntegrante.get(0).toLowerCase().contains("sim"));
    }

    @Test
    @DisplayName("FR-020/T022E: integrante não convocado para o tipo do ensaio é ignorado em silêncio")
    void registrarVoto_integranteNaoConvocado_naoGravaNemConfirma() {
        // MEMBRO fica fora da coluna VOCAL; só a líder e o MEMBRO_2 são convocados
        integrantes = new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2).comTipo(TipoEnsaio.VOCAL, LIDER, MEMBRO_2);
        service = new RehearsalVotingService(
                repositorio, notificacao, () -> AGORA, telefone -> Set.of(LIDER).contains(telefone), integrantes);
        service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");
        int salvamentosAntes = repositorio.salvos.size();

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        assertTrue(ultimoSalvo().votos().isEmpty(), "não deve gravar o voto de quem não é convocado");
        assertEquals(salvamentosAntes, repositorio.salvos.size(), "não deve salvar de novo");
        assertTrue(notificacao.paraIntegrante.isEmpty(), "não deve responder a quem foi ignorado");
    }

    @Test
    @DisplayName("FR-020/T022E: a líder não vota, mesmo estando no cadastro de convocados do tipo")
    void registrarVoto_lider_ehIgnoradaEmSilencio() {
        // no setUp a LIDER está na lista de elegíveis de todos os tipos, então só a regra "líder não vota" a barra
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");
        int salvamentosAntes = repositorio.salvos.size();

        service.registrarVoto(LIDER, Voto.Escolha.SIM, null);

        assertTrue(ultimoSalvo().votos().isEmpty(), "não deve gravar o voto da líder");
        assertEquals(salvamentosAntes, repositorio.salvos.size(), "não deve salvar de novo");
        assertTrue(notificacao.paraIntegrante.isEmpty(), "não deve responder à líder");
    }

    @Test
    @DisplayName("FR-021/FR-022: com mais de um ensaio pendente, o voto vale só para o ensaio do tipo informado")
    void registrarVoto_maisDeUmPendente_tipoInformado_gravaSoNoEnsaioDoTipo() {
        // no setUp o MEMBRO é convocado para todos os tipos, então ele tem os dois ensaios pendentes
        Ensaio vocal = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");
        Ensaio geral = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-26 19:00", "Estúdio Y");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, TipoEnsaio.VOCAL);

        assertEquals(List.of(new Voto(MEMBRO_ID, vocal.id(), Voto.Escolha.SIM, AGORA)), vocal.votos());
        assertTrue(geral.votos().isEmpty(), "o outro ensaio pendente não deve receber o voto");
        assertEquals(1, notificacao.paraIntegrante.size());
        assertTrue(notificacao.paraIntegrante.get(0).toLowerCase().contains("sim"));
    }

    @Test
    @DisplayName(
            "FR-022/P-030: com mais de um pendente e tipo que não bate com nenhum, não grava e pede o tipo listando os abertos")
    void registrarVoto_maisDeUmPendente_tipoIncompativel_naoGravaEPedeOTipo() {
        Ensaio vocal = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");
        Ensaio geral = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-26 19:00", "Estúdio Y");
        int salvamentosAntes = repositorio.salvos.size();

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, TipoEnsaio.INSTRUMENTAL);

        assertTrue(vocal.votos().isEmpty(), "não deve gravar em nenhum ensaio");
        assertTrue(geral.votos().isEmpty(), "não deve gravar em nenhum ensaio");
        assertEquals(salvamentosAntes, repositorio.salvos.size(), "não deve salvar de novo");
        assertEquals(1, notificacao.paraIntegrante.size());
        assertPedidoDeTipo(notificacao.paraIntegrante.get(0));
    }

    @Test
    @DisplayName(
            "FR-022/P-030: com mais de um pendente e sem tipo informado, não grava e pede o tipo listando os abertos")
    void registrarVoto_maisDeUmPendente_semTipo_naoGravaEPedeOTipo() {
        Ensaio vocal = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");
        Ensaio geral = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-26 19:00", "Estúdio Y");
        int salvamentosAntes = repositorio.salvos.size();

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        assertTrue(vocal.votos().isEmpty(), "não deve gravar em nenhum ensaio");
        assertTrue(geral.votos().isEmpty(), "não deve gravar em nenhum ensaio");
        assertEquals(salvamentosAntes, repositorio.salvos.size(), "não deve salvar de novo");
        assertEquals(1, notificacao.paraIntegrante.size());
        assertPedidoDeTipo(notificacao.paraIntegrante.get(0));
    }

    @Test
    @DisplayName(
            "FR-021/FR-022: convocado para só um dos ensaios abertos tem um único pendente, e o voto vale sem tipo")
    void registrarVoto_convocadoParaSoUmDosAbertos_gravaNeleSemPedirOTipo() {
        // MEMBRO fica fora da coluna VOCAL: dos dois ensaios abertos, só o GERAL o convoca
        integrantes = new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2).comTipo(TipoEnsaio.VOCAL, LIDER, MEMBRO_2);
        service = new RehearsalVotingService(
                repositorio, notificacao, () -> AGORA, telefone -> Set.of(LIDER).contains(telefone), integrantes);
        Ensaio vocal = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");
        Ensaio geral = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-26 19:00", "Estúdio Y");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        assertEquals(List.of(new Voto(MEMBRO_ID, geral.id(), Voto.Escolha.SIM, AGORA)), geral.votos());
        assertTrue(vocal.votos().isEmpty(), "o ensaio que não o convoca não deve receber o voto");
        assertEquals(1, notificacao.paraIntegrante.size());
        assertFalse(
                notificacao.paraIntegrante.get(0).toLowerCase().contains("mais de um ensaio aberto"),
                "com um único pendente não há o que desambiguar");
    }

    @Test
    @DisplayName(
            "Quota do Sheets: o cadastro é consultado uma vez por tipo, mesmo com vários ensaios abertos do mesmo tipo")
    void registrarVoto_consultaOCadastroUmaVezPorTipo() {
        service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");
        // FR-027 impede criar o segundo; ele vem direto do repositório, como um dado antigo
        repositorio.salvar(Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-26 19:00", "Estúdio Y", AGORA));
        integrantes.consultas = 0;

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        assertEquals(1, integrantes.consultas);
    }

    /** P-030: pedido de desambiguação, com os tipos dos ensaios abertos na ordem do repositório. */
    private void assertPedidoDeTipo(String mensagem) {
        String texto = mensagem.toLowerCase();
        assertTrue(texto.contains("mais de um ensaio aberto"), "deve explicar o motivo: " + mensagem);
        assertTrue(texto.contains("sim, vocal"), "deve dar o exemplo de formato: " + mensagem);
        assertTrue(texto.contains("ensaios abertos: vocal, geral"), "deve listar os abertos: " + mensagem);
    }

    private static final String PEDIDO_DE_MOTIVO =
            "Sua resposta *NÃO* foi registrada.\nQual o motivo? Responda em uma mensagem.";

    @Test
    @DisplayName("T028/FR-009: NAO sem motivo manda UMA mensagem, a do pedido de motivo, e deixa o voto aguardando")
    void registrarVoto_naoSemMotivo_pedeOMotivoEmUmaMensagem() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, null);

        assertEquals(List.of(MEMBRO + ": " + PEDIDO_DE_MOTIVO), notificacao.paraIntegrante);
        assertEquals(
                List.of(new Voto(MEMBRO_ID, ensaio.id(), Voto.Escolha.NAO, AGORA, null, true)),
                ultimoSalvo().votos());
    }

    @Test
    @DisplayName("T028/FR-007: NAO com motivo confirma com 'Motivo: ...' e não pede o motivo")
    void registrarVoto_naoComMotivo_confirmaComOMotivoSemPedir() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");

        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, "vou trabalhar");

        assertEquals(
                List.of(MEMBRO + ": Sua resposta *NÃO* foi registrada.\nMotivo: vou trabalhar"),
                notificacao.paraIntegrante);
        assertEquals(
                List.of(new Voto(MEMBRO_ID, ensaio.id(), Voto.Escolha.NAO, AGORA, "vou trabalhar", false)),
                ultimoSalvo().votos());
    }

    @Test
    @DisplayName("T028/FR-009: registrarMotivo com voto aguardando grava, salva, confirma e devolve true")
    void registrarMotivo_votoAguardando_gravaSalvaEConfirma() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, null);
        notificacao.paraIntegrante.clear();

        boolean registrou = service.registrarMotivo(MEMBRO, "vou trabalhar");

        assertTrue(registrou);
        assertEquals(
                List.of(new Voto(MEMBRO_ID, ensaio.id(), Voto.Escolha.NAO, AGORA, "vou trabalhar", false)),
                ultimoSalvo().votos());
        assertEquals(List.of(MEMBRO + ": Motivo registrado: vou trabalhar"), notificacao.paraIntegrante);
    }

    @Test
    @DisplayName("T028/FR-009: registrarMotivo sem voto aguardando devolve false e não envia nada")
    void registrarMotivo_semVotoAguardando_devolveFalseSemEnviar() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, "vou trabalhar");
        notificacao.paraIntegrante.clear();

        assertFalse(service.registrarMotivo(MEMBRO, "outro motivo"));
        assertFalse(service.registrarMotivo(MEMBRO_2, "qualquer coisa"));

        assertTrue(notificacao.paraIntegrante.isEmpty());
        assertEquals("vou trabalhar", ultimoSalvo().votos().get(0).motivo());
    }

    @Test
    @DisplayName("T028/FR-009: registrarMotivo com texto em branco devolve false, não grava e não envia")
    void registrarMotivo_textoEmBranco_devolveFalse() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X");
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, null);
        notificacao.paraIntegrante.clear();

        assertFalse(service.registrarMotivo(MEMBRO, "   "));
        assertFalse(service.registrarMotivo(MEMBRO, null));

        assertTrue(notificacao.paraIntegrante.isEmpty());
        assertTrue(ultimoSalvo().votos().get(0).aguardandoMotivo());
    }

    @Test
    @DisplayName("T028/FR-009: com dois ensaios abertos aguardando, o motivo vale nos dois e vai uma confirmação só")
    void registrarMotivo_doisEnsaiosAguardando_gravaNosDoisComUmaConfirmacao() {
        Ensaio vocal = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X");
        Ensaio geral = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "2026-09-26 19:00", "Estúdio Y");
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, TipoEnsaio.VOCAL, null);
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, TipoEnsaio.GERAL, null);
        notificacao.paraIntegrante.clear();

        assertTrue(service.registrarMotivo(MEMBRO, "vou viajar"));

        assertEquals("vou viajar", vocal.votos().get(0).motivo());
        assertFalse(vocal.votos().get(0).aguardandoMotivo());
        assertEquals("vou viajar", geral.votos().get(0).motivo());
        assertFalse(geral.votos().get(0).aguardandoMotivo());
        assertEquals(List.of(MEMBRO + ": Motivo registrado: vou viajar"), notificacao.paraIntegrante);
    }

    @Test
    @DisplayName("T028/FR-016: com a votação encerrada, registrarMotivo devolve false e não envia nada")
    void registrarMotivo_votacaoEncerrada_devolveFalse() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.SIM, null);
        assertEquals(
                Ensaio.Status.ENCERRADA,
                repositorio.buscarPorId(ensaio.id()).orElseThrow().status());
        notificacao.paraIntegrante.clear();

        assertFalse(service.registrarMotivo(MEMBRO, "vou trabalhar"));

        assertTrue(notificacao.paraIntegrante.isEmpty());
        assertNull(ensaio.votos().get(0).motivo());
    }

    @Test
    @DisplayName("T028/FR-007: o relatório lista cada 'não' com o motivo ou 'não informou', na ordem do cadastro")
    void relatorio_listaOsMotivosDoNaoNaOrdemDoCadastro() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        service.registrarVoto(MEMBRO_2, Voto.Escolha.NAO, null, null);
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, "vou trabalhar");

        assertEquals(1, notificacao.paraLider.size());
        assertTrue(
                notificacao
                        .paraLider
                        .get(0)
                        .contains("Presença: 0,0% (0 de 2)"
                                + "\n\n*Motivos do não:*\n- Nome 1111: vou trabalhar\n- Nome 2222: não informou"),
                notificacao.paraLider.get(0));
        assertTrue(
                notificacao
                        .paraLider
                        .get(0)
                        .endsWith("\n\nA confirmação ficou abaixo de 50%. O ensaio vai acontecer mesmo assim?"),
                "a pergunta de quórum baixo continua no fim");
    }

    @Test
    @DisplayName("T028/FR-007: o relatório sem nenhum 'não' não traz a seção de motivos")
    void relatorio_semNao_naoTrazSecaoDeMotivos() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.SIM, null);

        assertFalse(notificacao.paraLider.get(0).contains("Motivos do não"));
    }

    @Test
    @DisplayName("T028/FR-007: o relatório com 'não' e quórum atingido traz a seção logo depois da linha de presença")
    void relatorio_naoComQuorum_trazSecaoDepoisDaPresenca() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null, "vou trabalhar");
        service.registrarVoto(MEMBRO_2, Voto.Escolha.SIM, null);

        assertTrue(
                notificacao
                        .paraLider
                        .get(0)
                        .endsWith("Presença: 50,0% (1 de 2)\n\n*Motivos do não:*\n- Nome 1111: vou trabalhar"),
                notificacao.paraLider.get(0));
    }

    private Ensaio ultimoSalvo() {
        return repositorio.salvos.get(repositorio.salvos.size() - 1);
    }

    // ---- fakes ----

    static class FakeIntegrantes implements IntegranteRepositoryPort {
        private final Map<TipoEnsaio, List<String>> porTipo = new EnumMap<>(TipoEnsaio.class);
        int consultas;

        /** Mesmos telefones para qualquer tipo. */
        FakeIntegrantes(String... telefones) {
            for (TipoEnsaio tipo : TipoEnsaio.values()) {
                porTipo.put(tipo, List.of(telefones));
            }
        }

        FakeIntegrantes comTipo(TipoEnsaio tipo, String... telefones) {
            porTipo.put(tipo, List.of(telefones));
            return this;
        }

        @Override
        public List<String> buscarTelefonesElegiveis(TipoEnsaio tipo) {
            consultas++;
            return porTipo.get(tipo);
        }

        @Override
        public Map<String, String> buscarNomesElegiveis(TipoEnsaio tipo) {
            consultas++;
            Map<String, String> nomes = new java.util.LinkedHashMap<>();
            porTipo.get(tipo)
                    .forEach(telefone -> nomes.put(telefone, "Nome " + telefone.substring(telefone.length() - 4)));
            return nomes;
        }
    }

    static class FakeRehearsalRepository implements RehearsalRepositoryPort {
        final List<Ensaio> salvos = new ArrayList<>();

        @Override
        public void salvar(Ensaio ensaio) {
            // como no banco: salvar de novo o mesmo id atualiza, não duplica
            salvos.remove(ensaio);
            salvos.add(ensaio);
        }

        @Override
        public Optional<Ensaio> buscarPorId(String ensaioId) {
            return salvos.stream().filter(e -> e.id().equals(ensaioId)).findFirst();
        }

        @Override
        public List<Ensaio> buscarComVotacaoAberta() {
            return salvos.stream()
                    .filter(e -> e.status() == Ensaio.Status.VOTACAO_ABERTA)
                    .toList();
        }

        @Override
        public List<Ensaio> buscarAguardandoMotivo(String integranteId) {
            return salvos.stream()
                    .filter(e -> e.status() == Ensaio.Status.VOTACAO_ABERTA)
                    .filter(e -> e.votos().stream()
                            .anyMatch(v -> v.integranteId().equals(integranteId) && v.aguardandoMotivo()))
                    .toList();
        }

        @Override
        public List<Ensaio> buscarConfirmados() {
            return salvos.stream()
                    .filter(e -> e.decisaoFinal() == Ensaio.DecisaoFinal.CONFIRMADO)
                    .toList();
        }

        @Override
        public Optional<Ensaio> buscarMaisRecente(TipoEnsaio tipo) {
            return salvos.stream()
                    .filter(e -> tipo == null || e.tipo() == tipo)
                    .max(Comparator.comparing(Ensaio::criadoEm));
        }

        @Override
        public Optional<Ensaio> buscarMaisRecenteComDecisaoPendente(TipoEnsaio tipo) {
            return salvos.stream()
                    .filter(e -> e.decisaoFinal() == Ensaio.DecisaoFinal.PENDENTE)
                    .filter(e -> tipo == null || e.tipo() == tipo)
                    .max(Comparator.comparing(Ensaio::criadoEm));
        }
    }

    @Test
    @DisplayName("FR-006/FR-010: quando o último elegível vota, a votação encerra e a líder recebe o relatório")
    void ultimoVoto_encerraEEnviaRelatorioParaALider() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        assertTrue(notificacao.paraLider.isEmpty(), "ainda falta um voto");

        service.registrarVoto(MEMBRO_2, Voto.Escolha.NAO, null);

        assertEquals(
                Ensaio.Status.ENCERRADA,
                repositorio.buscarPorId(ensaio.id()).orElseThrow().status());
        assertEquals(1, notificacao.paraLider.size());
        assertEquals(
                """
                *Relatório do ensaio geral*
                Data e hora: 01/11/2026 17:30
                Local: igreja

                Confirmados: 1
                Recusaram: 1
                Não responderam: 0
                Presença: 50,0% (1 de 2)

                *Motivos do não:*
                - Nome 2222: não informou""",
                notificacao.paraLider.get(0));
    }

    @Test
    @DisplayName("FR-012: com 50% ou mais de sim, o relatório não traz a pergunta extra")
    void relatorioComQuorum_naoTrazPerguntaExtra() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.SIM, null);

        assertFalse(notificacao.paraLider.get(0).contains("mesmo assim"));
    }

    @Test
    @DisplayName("FR-011: abaixo de 50% de sim, o relatório pergunta à líder se o ensaio vai acontecer")
    void relatorioAbaixoDoQuorum_trazPerguntaExtra() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.NAO, null);

        assertTrue(
                notificacao
                        .paraLider
                        .get(0)
                        .endsWith("\n\nA confirmação ficou abaixo de 50%. O ensaio vai acontecer mesmo assim?"),
                notificacao.paraLider.get(0));
    }

    @Test
    @DisplayName("FR-005/FR-010: o último votante também recebe a confirmação do próprio voto")
    void ultimoVoto_tambemConfirmaParaQuemVotou() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.SIM, null);

        assertEquals(2, notificacao.paraIntegrante.size());
    }

    @Test
    @DisplayName("FR-016: voto em votação encerrada é descartado, sem confirmação nem novo relatório")
    void votoEmVotacaoEncerrada_ehDescartado() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.SIM, null);

        service.registrarVoto(ensaio.id(), MEMBRO, Voto.Escolha.NAO);

        assertEquals(2, notificacao.paraIntegrante.size());
        assertEquals(1, notificacao.paraLider.size());
    }

    private RehearsalVotingService serviceEm(Instant agora) {
        LeaderPolicyPort politica = telefone -> Set.of(LIDER).contains(telefone);
        return new RehearsalVotingService(repositorio, notificacao, () -> agora, politica, integrantes);
    }

    @Test
    @DisplayName("FR-008: processarPrazos lembra só os pendentes, uma vez, sem incluir a líder")
    void processarPrazos_vinteETresHoras_lembraPendentesUmaVez() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        RehearsalVotingService depois = serviceEm(AGORA.plus(Duration.ofHours(23)));

        depois.processarPrazos();
        depois.processarPrazos();

        assertEquals(2, notificacao.paraTodos.size(), "o pedido inicial e um único lembrete");
        Notificacao lembrete = notificacao.paraTodos.get(1);
        assertEquals(List.of(MEMBRO_2), lembrete.telefones());
        assertEquals(
                """
                *Lembrete: ensaio geral*
                Data e hora: 01/11/2026 17:30
                Local: igreja

                Falta 1 hora para encerrar a votação e ainda não recebi sua resposta.
                Responda *SIM* ou *NÃO* e o tipo do ensaio. Exemplo: *sim, geral*.""",
                lembrete.mensagem());
        assertTrue(notificacao.paraLider.isEmpty());
    }

    @Test
    @DisplayName("FR-007: antes de 23h, processarPrazos não faz nada")
    void processarPrazos_antesDoLembrete_naoFazNada() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        serviceEm(AGORA.plus(Duration.ofHours(22))).processarPrazos();

        assertEquals(1, notificacao.paraTodos.size());
        assertTrue(notificacao.paraLider.isEmpty());
    }

    @Test
    @DisplayName("FR-007/FR-009/FR-010: com 24h, encerra, persiste e manda o relatório com quem não respondeu")
    void processarPrazos_vinteEQuatroHoras_encerraERelata() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        // NAO: abaixo do quórum, para não haver o aviso de confirmado (FR-004) entre as mensagens a todos
        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null);
        RehearsalVotingService depois = serviceEm(AGORA.plus(Duration.ofHours(24)));

        depois.processarPrazos();
        depois.processarPrazos();

        assertEquals(
                Ensaio.Status.ENCERRADA,
                repositorio.buscarPorId(ensaio.id()).orElseThrow().status());
        assertEquals(1, notificacao.paraLider.size());
        assertTrue(notificacao.paraLider.get(0).contains("Não responderam: 1"), notificacao.paraLider.get(0));
        assertEquals(1, notificacao.paraTodos.size(), "sem lembrete depois do prazo");
    }

    @Test
    @DisplayName("Edge Case: ensaios abertos em paralelo têm prazos independentes")
    void processarPrazos_ensaiosEmParalelo_prazosIndependentes() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        // tipo diferente: FR-027 não deixa abrir dois do mesmo tipo
        serviceEm(AGORA.plus(Duration.ofHours(6))).criarEnsaio(LIDER, TipoEnsaio.VOCAL, "02/11/2026 17:30", "igreja");

        serviceEm(AGORA.plus(Duration.ofHours(24))).processarPrazos();

        assertEquals(1, notificacao.paraLider.size());
        assertEquals(1, repositorio.buscarComVotacaoAberta().size());
    }

    @Test
    @DisplayName("FR-015: remarcar por quem não é líder lança exceção e não altera o ensaio")
    void remarcar_naoLider_rejeitaSemAlterar() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");

        assertThrows(NaoAutorizadoException.class, () -> service.remarcar(MEMBRO, null, "08/11/2026 19:00"));

        assertEquals(
                "01/11/2026 17:30",
                repositorio.buscarPorId(ensaio.id()).orElseThrow().dataHora());
        assertEquals(1, notificacao.paraTodos.size());
    }

    @Test
    @DisplayName("FR-014: remarcar persiste a nova data e avisa todos os elegíveis, menos a líder, que foi remarcado")
    void remarcar_lider_persisteEAvisaTodos() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        Ensaio remarcado = service.remarcar(LIDER, null, "08/11/2026 19:00");

        assertEquals(ensaio.id(), remarcado.id());
        assertEquals(
                "08/11/2026 19:00",
                repositorio.buscarPorId(ensaio.id()).orElseThrow().dataHora());
        assertTrue(repositorio.buscarPorId(ensaio.id()).orElseThrow().votos().isEmpty());
        Notificacao aviso = notificacao.paraTodos.get(1);
        assertEquals(List.of(MEMBRO, MEMBRO_2), aviso.telefones());
        assertEquals(
                """
                *Ensaio geral REMARCADO*

                Nova data e hora: 08/11/2026 19:00
                Local: igreja

                A votação recomeçou e a resposta anterior não vale mais.
                Você vai estar presente?
                Responda *SIM* ou *NÃO* e o tipo do ensaio. Exemplo: *sim, geral*.""",
                aviso.mensagem());
    }

    @Test
    @DisplayName("FR-013: decisão de 2026-10-30, sem tipo remarca o ensaio criado por último")
    void remarcar_semTipo_escolheOMaisRecente() {
        Ensaio antigo = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "01/11/2026 17:30", "igreja");
        Ensaio recente =
                serviceEm(AGORA.plusSeconds(60)).criarEnsaio(LIDER, TipoEnsaio.GERAL, "02/11/2026 17:30", "igreja");

        assertEquals(
                recente.id(),
                serviceEm(AGORA.plusSeconds(120))
                        .remarcar(LIDER, null, "08/11/2026 19:00")
                        .id());
        assertEquals(
                "01/11/2026 17:30",
                repositorio.buscarPorId(antigo.id()).orElseThrow().dataHora());
    }

    @Test
    @DisplayName("FR-013: decisão de 2026-10-30, com tipo remarca o mais recente daquele tipo")
    void remarcar_comTipo_filtraPeloTipo() {
        Ensaio vocal = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "01/11/2026 17:30", "igreja");
        serviceEm(AGORA.plusSeconds(60)).criarEnsaio(LIDER, TipoEnsaio.GERAL, "02/11/2026 17:30", "igreja");

        assertEquals(
                vocal.id(),
                serviceEm(AGORA.plusSeconds(120))
                        .remarcar(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00")
                        .id());
    }

    @Test
    @DisplayName("FR-013: sem ensaio para remarcar, lança EnsaioNaoEncontradoException e não avisa ninguém")
    void remarcar_semEnsaio_lancaExcecao() {
        assertThrows(EnsaioNaoEncontradoException.class, () -> service.remarcar(LIDER, null, "08/11/2026 19:00"));

        assertTrue(notificacao.paraTodos.isEmpty());
    }

    @Test
    @DisplayName(
            "T006: criarEnsaio com data que não dá para entender lança DataHoraInvalidaException, sem salvar nem notificar")
    void criarEnsaio_dataInvalida_naoSalvaNemNotifica() {
        assertThrows(
                DataHoraInvalidaException.class,
                () -> service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "amanhã", "Estúdio X"));

        assertTrue(repositorio.salvos.isEmpty());
        assertTrue(notificacao.paraIntegrante.isEmpty());
        assertTrue(notificacao.paraTodos.isEmpty());
        assertTrue(notificacao.paraLider.isEmpty());
    }

    @Test
    @DisplayName("T006: remarcar com data inválida lança exceção e não altera o ensaio nem avisa ninguém")
    void remarcar_dataInvalida_naoAlteraNemAvisa() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        assertThrows(DataHoraInvalidaException.class, () -> service.remarcar(LIDER, null, "amanhã"));

        Ensaio guardado = repositorio.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals("01/11/2026 17:30", guardado.dataHora());
        assertEquals(1, guardado.votos().size());
        assertTrue(guardado.historicoRemarcacoes().isEmpty());
        assertEquals(1, notificacao.paraTodos.size());
    }

    @Test
    @DisplayName("T054: resumo de presença do ensaio mais recente separa quem vai, quem não vai e quem não respondeu")
    void resumoDePresenca_separaPorResposta() {
        integrantes = new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2, "5511999993333");
        service = serviceEm(AGORA);
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.NAO, null);

        assertEquals(
                """
                *Presença no ensaio geral*
                Data e hora: 01/11/2026 17:30
                Local: igreja

                *Confirmados (1):*
                - Nome 1111

                *Não vão (1):*
                - Nome 2222

                *Sem resposta (1):*
                - Nome 3333""",
                service.resumoDePresenca(null).orElseThrow());
    }

    @Test
    @DisplayName("T054: quem não respondeu no prazo aparece como sem resposta, e lista vazia mostra 'ninguém'")
    void resumoDePresenca_naoRespondeuEListaVazia() {
        service.criarEnsaio(LIDER, TipoEnsaio.GERAL, "01/11/2026 17:30", "igreja");
        serviceEm(AGORA.plus(Duration.ofHours(24))).processarPrazos();

        String resumo = service.resumoDePresenca(null).orElseThrow();

        assertTrue(resumo.contains("*Confirmados (0):*\n- ninguém"), resumo);
        assertTrue(resumo.contains("*Sem resposta (2):*\n- Nome 1111\n- Nome 2222"), resumo);
    }

    @Test
    @DisplayName("T054: com tipo, o resumo é do ensaio mais recente daquele tipo")
    void resumoDePresenca_comTipo() {
        service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "01/11/2026 17:30", "igreja");
        serviceEm(AGORA.plusSeconds(60)).criarEnsaio(LIDER, TipoEnsaio.GERAL, "02/11/2026 17:30", "igreja");

        assertTrue(service.resumoDePresenca(TipoEnsaio.VOCAL).orElseThrow().startsWith("*Presença no ensaio vocal*"));
    }

    @Test
    @DisplayName("T054: sem ensaio, não há resumo")
    void resumoDePresenca_semEnsaio() {
        assertTrue(service.resumoDePresenca(null).isEmpty());
    }

    // ---- T017: confirmação automática (FR-004) e bloqueio do mesmo tipo (FR-027) ----

    private static final String AVISO_VOCAL_CONFIRMADO =
            """
            *Ensaio vocal confirmado*

            Data e hora: 08/11/2026 19:00
            Local: igreja

            A votação atingiu 50% de confirmação: o ensaio vai acontecer.""";

    @Test
    @DisplayName(
            "FR-004/T017: o último voto com 50% ou mais de sim confirma o ensaio e avisa os convocados sem a líder")
    void ultimoVoto_noQuorum_confirmaEAvisaOsConvocados() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.NAO, null);

        Ensaio salvo = repositorio.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals(Ensaio.DecisaoFinal.CONFIRMADO, salvo.decisaoFinal());
        assertEquals(1, notificacao.paraLider.size(), "a líder continua recebendo o relatório");
        assertEquals(2, notificacao.paraTodos.size(), "o pedido inicial e o aviso de confirmado");
        Notificacao aviso = notificacao.paraTodos.get(1);
        assertEquals(List.of(MEMBRO, MEMBRO_2), aviso.telefones());
        assertEquals(AVISO_VOCAL_CONFIRMADO, aviso.mensagem());
    }

    @Test
    @DisplayName("FR-004/T017: o último voto abaixo de 50% deixa o ensaio PENDENTE, só com o relatório e a pergunta")
    void ultimoVoto_abaixoDoQuorum_continuaPendenteSemAvisoDeConfirmado() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00", "igreja");

        service.registrarVoto(MEMBRO, Voto.Escolha.NAO, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.NAO, null);

        Ensaio salvo = repositorio.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals(Ensaio.DecisaoFinal.PENDENTE, salvo.decisaoFinal());
        assertEquals(Ensaio.Status.ENCERRADA, salvo.status());
        assertEquals(1, notificacao.paraLider.size());
        assertTrue(notificacao.paraLider.get(0).endsWith("O ensaio vai acontecer mesmo assim?"));
        assertEquals(1, notificacao.paraTodos.size(), "só o pedido inicial, sem aviso de confirmado");
    }

    @Test
    @DisplayName("FR-004/T017: por prazo com 50% ou mais de sim, confirma o ensaio e avisa os convocados sem a líder")
    void processarPrazos_noQuorum_confirmaEAvisaOsConvocados() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);

        serviceEm(AGORA.plus(Duration.ofHours(24))).processarPrazos();

        Ensaio salvo = repositorio.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals(Ensaio.DecisaoFinal.CONFIRMADO, salvo.decisaoFinal());
        assertEquals(1, notificacao.paraLider.size());
        assertEquals(2, notificacao.paraTodos.size(), "o pedido inicial e o aviso de confirmado");
        Notificacao aviso = notificacao.paraTodos.get(1);
        assertEquals(List.of(MEMBRO, MEMBRO_2), aviso.telefones());
        assertEquals(AVISO_VOCAL_CONFIRMADO, aviso.mensagem());
    }

    @Test
    @DisplayName("FR-004/T017: por prazo abaixo de 50%, o ensaio fica PENDENTE e só a líder recebe o relatório")
    void processarPrazos_abaixoDoQuorum_continuaPendenteSemAvisoDeConfirmado() {
        Ensaio ensaio = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00", "igreja");

        serviceEm(AGORA.plus(Duration.ofHours(24))).processarPrazos();

        Ensaio salvo = repositorio.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals(Ensaio.DecisaoFinal.PENDENTE, salvo.decisaoFinal());
        assertEquals(Ensaio.Status.ENCERRADA, salvo.status());
        assertEquals(1, notificacao.paraLider.size());
        assertTrue(notificacao.paraLider.get(0).endsWith("O ensaio vai acontecer mesmo assim?"));
        assertEquals(1, notificacao.paraTodos.size(), "só o pedido inicial, sem aviso de confirmado");
    }

    @Test
    @DisplayName(
            "FR-027/T017: com outro ensaio do mesmo tipo em votação, criarEnsaio é bloqueado e não salva nem envia")
    void criarEnsaio_mesmoTipoComVotacaoAberta_bloqueiaSemSalvarNemEnviar() {
        service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00", "igreja");

        EnsaioDoMesmoTipoAbertoException erro = assertThrows(
                EnsaioDoMesmoTipoAbertoException.class,
                () -> service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "15/11/2026 19:00", "estúdio"));

        assertEquals("08/11/2026 19:00", erro.dataHora());
        assertEquals(1, repositorio.salvos.size(), "só o primeiro ensaio foi salvo");
        assertEquals(1, notificacao.paraTodos.size(), "só o pedido do primeiro ensaio foi enviado");
    }

    @Test
    @DisplayName("FR-027/T017: ensaio de outro tipo com votação aberta não bloqueia, cria normalmente")
    void criarEnsaio_tipoDiferenteComVotacaoAberta_criaNormalmente() {
        service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00", "igreja");

        Ensaio criado = service.criarEnsaio(LIDER, TipoEnsaio.INSTRUMENTAL, "09/11/2026 19:00", "estúdio");

        assertEquals(TipoEnsaio.INSTRUMENTAL, criado.tipo());
        assertEquals(2, repositorio.salvos.size());
        assertEquals(2, notificacao.paraTodos.size());
    }

    @Test
    @DisplayName("FR-027/T017: com a votação do mesmo tipo já encerrada, criarEnsaio cria normalmente")
    void criarEnsaio_mesmoTipoComVotacaoEncerrada_criaNormalmente() {
        service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "08/11/2026 19:00", "igreja");
        service.registrarVoto(MEMBRO, Voto.Escolha.SIM, null);
        service.registrarVoto(MEMBRO_2, Voto.Escolha.SIM, null);

        Ensaio criado = service.criarEnsaio(LIDER, TipoEnsaio.VOCAL, "15/11/2026 19:00", "igreja");

        assertEquals("15/11/2026 19:00", criado.dataHora());
        assertEquals(2, repositorio.salvos.size());
    }

    record Notificacao(List<String> telefones, String mensagem) {}

    static class FakeNotification implements NotificationPort {
        final List<String> paraIntegrante = new ArrayList<>();
        final List<Notificacao> paraTodos = new ArrayList<>();
        final List<String> paraLider = new ArrayList<>();

        @Override
        public void notificarIntegrante(String telefone, String mensagem) {
            paraIntegrante.add(telefone + ": " + mensagem);
        }

        @Override
        public void notificarTodos(List<String> telefones, String mensagem) {
            paraTodos.add(new Notificacao(telefones, mensagem));
        }

        @Override
        public void notificarLider(String mensagem) {
            paraLider.add(mensagem);
        }
    }
}
