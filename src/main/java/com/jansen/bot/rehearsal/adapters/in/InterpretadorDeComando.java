package com.jansen.bot.rehearsal.adapters.in;

import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Reconhece, sem IA, mensagens que começam com "cheguei" ou "acabou" e, opcionalmente, o tipo do
 * ensaio (FR-012, FR-016; research D14). Estrito como o {@link InterpretadorDeVoto}: na dúvida
 * devolve vazio e a mensagem segue para a IA.
 */
@Component
public class InterpretadorDeComando {

    /** Palavras que podem vir entre o comando e o tipo ("cheguei no ensaio geral"). */
    private static final Set<String> LIGACOES = Set.of("no", "na", "ao", "pro", "pra", "para", "o", "ensaio");

    public Optional<ComandoInterpretado> interpretar(String texto) {
        // pergunta não é comando ("cheguei?")
        if (texto == null || texto.contains("?")) {
            return Optional.empty();
        }
        String[] palavras = TextoDeMensagem.normalizar(texto).split(" ");
        Optional<ComandoInterpretado.Comando> comando = comandoDe(palavras[0]);
        if (comando.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ComandoInterpretado(comando.get(), tipoApos(palavras)));
    }

    private Optional<ComandoInterpretado.Comando> comandoDe(String palavra) {
        return switch (palavra) {
            case "cheguei" -> Optional.of(ComandoInterpretado.Comando.CHEGUEI);
            case "acabou" -> Optional.of(ComandoInterpretado.Comando.ACABOU);
            default -> Optional.empty();
        };
    }

    /** Pula as ligações logo após o comando; a palavra seguinte é o tipo ou não há tipo. */
    private @Nullable TipoEnsaio tipoApos(String[] palavras) {
        int i = 1;
        while (i < palavras.length && LIGACOES.contains(palavras[i])) {
            i++;
        }
        return i < palavras.length ? TextoDeMensagem.tipoDe(palavras[i]) : null;
    }
}
