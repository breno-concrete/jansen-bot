package com.jansen.bot.scheduler;

import com.jansen.bot.rehearsal.application.RehearsalVotingService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** FR-007, FR-008: verifica lembretes e prazos das votações de ensaio. */
@Component
public class RehearsalVotingScheduler {

    private final RehearsalVotingService votacao;

    public RehearsalVotingScheduler(RehearsalVotingService votacao) {
        this.votacao = votacao;
    }

    /**
     * Roda a cada 5 minutos.
     */
    @Scheduled(cron = "0 */5 * * * *")
    public void processarPrazos() {
        votacao.processarPrazos();
    }
}
