package com.jansen.bot.rehearsal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Resumo gerado ao encerrar uma votação (data-model.md § RelatorioVotacao; FR-010/FR-011).
 * Calculado, não persistido. A soma das contagens deve fechar com o total de elegíveis (FR-018).
 * O total vem do cadastro vigente, calculado por quem cria o relatório; aqui ele é só validado.
 * A decisão de quórum vem de {@link RegraDeQuorum} (research.md D6).
 */
public record RelatorioVotacao(
        String ensaioId,
        int totalIntegrantesElegiveis,
        int confirmados,
        int recusados,
        int naoRespondeu,
        boolean abaixoDoQuorum,
        List<MotivoDoNao> motivosDoNao) {

    /** Relatório sem motivos (spec-001). */
    public RelatorioVotacao(
            String ensaioId,
            int totalIntegrantesElegiveis,
            int confirmados,
            int recusados,
            int naoRespondeu,
            boolean abaixoDoQuorum) {
        this(ensaioId, totalIntegrantesElegiveis, confirmados, recusados, naoRespondeu, abaixoDoQuorum, List.of());
    }

    public RelatorioVotacao {
        // FR-018
        if (confirmados + recusados + naoRespondeu != totalIntegrantesElegiveis) {
            throw new IllegalArgumentException(
                    "confirmados + recusados + naoRespondeu deve ser igual a totalIntegrantesElegiveis");
        }
    }

    /** FR-010: porcentagem de "sim" sobre os elegíveis, só para exibição (o quórum fica em RegraDeQuorum, D6). */
    public String percentualSim() {
        if (totalIntegrantesElegiveis == 0) {
            return "0,0%";
        }
        BigDecimal percentual = BigDecimal.valueOf(confirmados * 100L)
                .divide(BigDecimal.valueOf(totalIntegrantesElegiveis), 1, RoundingMode.HALF_UP);
        return percentual.toPlainString().replace('.', ',') + "%";
    }
}
