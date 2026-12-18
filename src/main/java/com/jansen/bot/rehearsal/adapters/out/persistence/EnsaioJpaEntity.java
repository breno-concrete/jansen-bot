package com.jansen.bot.rehearsal.adapters.out.persistence;

import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.Presenca;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.domain.Voto;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Entidade JPA de {@link Ensaio} (só do adapter; o domínio não tem anotações JPA). */
@Entity
@Table(name = "ensaio")
class EnsaioJpaEntity {

    @Id
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoEnsaio tipo;

    @Column(name = "data_hora", nullable = false)
    private String dataHora;

    @Column(nullable = false)
    private String local;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "prazo_votacao_em", nullable = false)
    private Instant prazoVotacaoEm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Ensaio.Status status;

    @Enumerated(EnumType.STRING)
    @Column(name = "decisao_final", nullable = false)
    private Ensaio.DecisaoFinal decisaoFinal;

    @Column(name = "lembrete_enviado_em")
    private @Nullable Instant lembreteEnviadoEm;

    @Column(name = "inicio_em")
    private @Nullable Instant inicioEm;

    @Column(name = "encerrado_em")
    private @Nullable Instant encerradoEm;

    @Column(name = "lembrete_24h_enviado_em")
    private @Nullable Instant lembrete24hEnviadoEm;

    @Column(name = "lembrete_2h_enviado_em")
    private @Nullable Instant lembrete2hEnviadoEm;

    @ElementCollection
    @CollectionTable(name = "ensaio_remarcacao", joinColumns = @JoinColumn(name = "ensaio_id"))
    @OrderBy("remarcadoEm ASC")
    private List<RemarcacaoEmbeddable> historicoRemarcacoes = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "voto", joinColumns = @JoinColumn(name = "ensaio_id"))
    @OrderBy("respondidoEm ASC")
    private List<VotoEmbeddable> votos = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "presenca", joinColumns = @JoinColumn(name = "ensaio_id"))
    @OrderBy("chegouEm ASC")
    private List<PresencaEmbeddable> presencas = new ArrayList<>();

    protected EnsaioJpaEntity() {}

    static EnsaioJpaEntity de(Ensaio ensaio) {
        EnsaioJpaEntity e = new EnsaioJpaEntity();
        e.id = ensaio.id();
        e.tipo = ensaio.tipo();
        e.dataHora = ensaio.dataHora();
        e.local = ensaio.local();
        e.criadoEm = ensaio.criadoEm();
        e.prazoVotacaoEm = ensaio.prazoVotacaoEm();
        e.status = ensaio.status();
        e.decisaoFinal = ensaio.decisaoFinal();
        e.lembreteEnviadoEm = ensaio.lembreteEnviadoEm();
        e.inicioEm = ensaio.inicioEm();
        e.encerradoEm = ensaio.encerradoEm();
        e.lembrete24hEnviadoEm = ensaio.lembrete24hEnviadoEm();
        e.lembrete2hEnviadoEm = ensaio.lembrete2hEnviadoEm();
        ensaio.historicoRemarcacoes()
                .forEach(r -> e.historicoRemarcacoes.add(new RemarcacaoEmbeddable(r.dataHora(), r.remarcadoEm())));
        ensaio.votos()
                .forEach(v -> e.votos.add(new VotoEmbeddable(
                        v.integranteId(), v.escolha(), v.respondidoEm(), v.motivo(), v.aguardandoMotivo())));
        ensaio.presencas().forEach(p -> e.presencas.add(new PresencaEmbeddable(p.integranteId(), p.chegouEm())));
        return e;
    }

    Ensaio paraDominio() {
        List<Ensaio.Remarcacao> historico = historicoRemarcacoes.stream()
                .map(r -> new Ensaio.Remarcacao(r.dataHora, r.remarcadoEm))
                .toList();
        List<Voto> votosDominio = votos.stream()
                .map(v -> new Voto(v.integranteId, id, v.escolha, v.respondidoEm, v.motivo, v.aguardandoMotivo))
                .toList();
        List<Presenca> presencasDominio = presencas.stream()
                .map(p -> new Presenca(p.integranteId, p.chegouEm))
                .toList();
        return Ensaio.reconstituicao(id, tipo, dataHora, local, criadoEm, prazoVotacaoEm, status, decisaoFinal)
                .historicoRemarcacoes(historico)
                .votos(votosDominio)
                .lembreteEnviadoEm(lembreteEnviadoEm)
                .inicioEm(inicioEm)
                .encerradoEm(encerradoEm)
                .lembrete24hEnviadoEm(lembrete24hEnviadoEm)
                .lembrete2hEnviadoEm(lembrete2hEnviadoEm)
                .presencas(presencasDominio)
                .build();
    }

    @Embeddable
    static class VotoEmbeddable {

        @Column(name = "integrante_id", nullable = false)
        private String integranteId;

        @Enumerated(EnumType.STRING)
        @Column(nullable = false)
        private Voto.Escolha escolha;

        @Column(name = "respondido_em")
        private @Nullable Instant respondidoEm;

        @Column(name = "motivo")
        private @Nullable String motivo;

        @Column(name = "aguardando_motivo", nullable = false)
        private boolean aguardandoMotivo;

        protected VotoEmbeddable() {}

        VotoEmbeddable(
                String integranteId,
                Voto.Escolha escolha,
                @Nullable Instant respondidoEm,
                @Nullable String motivo,
                boolean aguardandoMotivo) {
            this.integranteId = integranteId;
            this.escolha = escolha;
            this.respondidoEm = respondidoEm;
            this.motivo = motivo;
            this.aguardandoMotivo = aguardandoMotivo;
        }
    }

    @Embeddable
    static class RemarcacaoEmbeddable {

        @Column(name = "data_hora", nullable = false)
        private String dataHora;

        @Column(name = "remarcado_em", nullable = false)
        private Instant remarcadoEm;

        protected RemarcacaoEmbeddable() {}

        RemarcacaoEmbeddable(String dataHora, Instant remarcadoEm) {
            this.dataHora = dataHora;
            this.remarcadoEm = remarcadoEm;
        }
    }

    @Embeddable
    static class PresencaEmbeddable {

        @Column(name = "integrante_id", nullable = false)
        private String integranteId;

        @Column(name = "chegou_em", nullable = false)
        private Instant chegouEm;

        protected PresencaEmbeddable() {}

        PresencaEmbeddable(String integranteId, Instant chegouEm) {
            this.integranteId = integranteId;
            this.chegouEm = chegouEm;
        }
    }
}
