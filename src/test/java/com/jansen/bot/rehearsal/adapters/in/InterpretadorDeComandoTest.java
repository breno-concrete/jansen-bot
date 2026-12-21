package com.jansen.bot.rehearsal.adapters.in;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jansen.bot.rehearsal.adapters.in.ComandoInterpretado.Comando;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** T038 / FR-012: parser de "cheguei" e "acabou" sem IA. Estrito: na dúvida não reconhece e segue para a IA. */
class InterpretadorDeComandoTest {

    private final InterpretadorDeComando interpretador = new InterpretadorDeComando();

    @ParameterizedTest
    @ValueSource(
            strings = {
                "cheguei",
                "Cheguei!",
                "CHEGUEI.",
                "cheguei, tô estacionando",
                "cheguei galera, tudo bem",
                "cheguei com o vocal"
            })
    @DisplayName("T038/FR-012: 'cheguei' (com ou sem texto depois) é CHEGUEI sem tipo, ignorando acento e pontuação")
    void reconheceCheguei(String texto) {
        assertEquals(Optional.of(new ComandoInterpretado(Comando.CHEGUEI, null)), interpretador.interpretar(texto));
    }

    @ParameterizedTest
    @ValueSource(strings = {"acabou", "ACABOU.", "Acabou!", "acabou o ensaio", "acabou, pessoal"})
    @DisplayName("T038: 'acabou' (com ou sem texto depois) é ACABOU sem tipo")
    void reconheceAcabou(String texto) {
        assertEquals(Optional.of(new ComandoInterpretado(Comando.ACABOU, null)), interpretador.interpretar(texto));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "cheguei vocal|CHEGUEI|VOCAL",
                "Cheguei, instrumental|CHEGUEI|INSTRUMENTAL",
                "cheguei no ensaio geral|CHEGUEI|GERAL",
                "cheguei pro vocal|CHEGUEI|VOCAL",
                "cheguei na geral|CHEGUEI|GERAL",
                "cheguei ao ensaio instrumental|CHEGUEI|INSTRUMENTAL",
                "CHEGUEI PARA O ENSAIO VOCAL!|CHEGUEI|VOCAL",
                "acabou geral|ACABOU|GERAL",
                "acabou o ensaio vocal|ACABOU|VOCAL"
            })
    @DisplayName("T038: o tipo logo depois do comando (pulando no/na/ao/pro/pra/para/o/ensaio) vira o tipo do comando")
    void reconheceComandoComTipo(String texto, Comando comando, TipoEnsaio tipo) {
        assertEquals(Optional.of(new ComandoInterpretado(comando, tipo)), interpretador.interpretar(texto));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "   ",
                "cheguei?",
                "quem chegou?",
                "acabou o ensaio?",
                "acabou?",
                "não cheguei",
                "chegueiii",
                "oi, cheguei",
                "ainda não acabou",
                "vocal",
                "chegou",
                "sim"
            })
    @DisplayName("T038: o que não começa exatamente com 'cheguei' ou 'acabou', ou é pergunta, não é reconhecido")
    void naoReconheceOQueNaoEComando(String texto) {
        assertEquals(Optional.empty(), interpretador.interpretar(texto));
    }
}
