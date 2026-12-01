package br.edu.ufersa.queerz.demo.tentativaQuiz.dto;

import br.edu.ufersa.queerz.demo.tentativaQuiz.TentativaQuiz;

import java.time.LocalDateTime;

public record TentativaResponse(
        Long id,
        Long quizId,
        String tituloQuiz,
        Long usuarioId,
        String nomeUsuario,
        String apelido,
        Integer pontuacaoFinal,
        Integer acertos,
        Integer totalPerguntas,
        Integer tempoTotalGasto,
        LocalDateTime dataFinalizacao
) {
    public static TentativaResponse from(TentativaQuiz tentativa) {
        return new TentativaResponse(
                tentativa.getId(),
                tentativa.getQuiz() != null ? tentativa.getQuiz().getId() : null,
                tentativa.getQuiz() != null ? tentativa.getQuiz().getTitulo() : "",
                tentativa.getUsuario() != null ? tentativa.getUsuario().getId() : null,
                tentativa.getUsuario() != null ? tentativa.getUsuario().getNome() : "Anônimo",
                tentativa.getApelido(),
                tentativa.getPontuacaoFinal(),
                tentativa.getAcertos(),
                tentativa.getTotalPerguntas(),
                tentativa.getTempoTotalGasto(),
                tentativa.getDataFinalizacao()
        );
    }

    /** Nome exibido no ranking: apelido (sala por PIN) ou nome do usuário. */
    public String nomeExibicao() {
        if (apelido != null && !apelido.isBlank()) {
            return apelido;
        }
        return nomeUsuario != null && !nomeUsuario.isBlank() ? nomeUsuario : "Participante";
    }
}
