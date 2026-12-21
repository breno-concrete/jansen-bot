package com.jansen.bot.rehearsal.adapters.in;

import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import java.text.Normalizer;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** Normalização e leitura do tipo de ensaio, comuns aos interpretadores de voto e de comando. */
final class TextoDeMensagem {

    private TextoDeMensagem() {}

    /** Sem acento, minúsculas, só letras e dígitos separados por um espaço. */
    static String normalizar(String texto) {
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** O tipo escrito por extenso ("vocal"), ou null se a palavra não for um tipo. */
    static @Nullable TipoEnsaio tipoDe(String palavra) {
        for (TipoEnsaio tipo : TipoEnsaio.values()) {
            if (tipo.name().toLowerCase(Locale.ROOT).equals(palavra)) {
                return tipo;
            }
        }
        return null;
    }
}
