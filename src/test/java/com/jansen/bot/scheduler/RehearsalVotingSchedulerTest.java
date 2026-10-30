package com.jansen.bot.scheduler;

import com.jansen.bot.rehearsal.application.RehearsalVotingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RehearsalVotingSchedulerTest {

    @Test
    @DisplayName("FR-007/FR-008: o agendador aciona o processamento dos prazos")
    void acionaProcessarPrazos() {
        RehearsalVotingService votacao = mock(RehearsalVotingService.class);

        new RehearsalVotingScheduler(votacao).processarPrazos();

        verify(votacao).processarPrazos();
    }
}
