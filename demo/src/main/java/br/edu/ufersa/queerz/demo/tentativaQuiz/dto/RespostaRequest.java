package br.edu.ufersa.queerz.demo.tentativaQuiz.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * {@code alternativaId} é opcional: ausente = tempo esgotado / sem resposta.
 * {@code tempoMs} é o tempo medido no cliente (só jogo individual); o servidor o limita e
 * o corrige (ver ValidacaoTempoDomainService). Na sala ao vivo o cliente NÃO envia tempo.
 */
public record RespostaRequest(

        @NotNull(message = "O id da pergunta é obrigatório")
        @Positive(message = "O id da pergunta deve ser positivo")
        Long perguntaId,

        @Positive(message = "O id da alternativa deve ser positivo")
        Long alternativaId,

        Long tempoMs
) {
    public RespostaRequest(Long perguntaId, Long alternativaId) {
        this(perguntaId, alternativaId, null);
    }
}
