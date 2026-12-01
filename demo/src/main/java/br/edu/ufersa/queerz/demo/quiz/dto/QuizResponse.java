// demo/src/main/java/br/edu/ufersa/queerz/demo/quiz/dto/QuizResponse.java
package br.edu.ufersa.queerz.demo.quiz.dto;

import br.edu.ufersa.queerz.demo.quiz.Privacidade;
import br.edu.ufersa.queerz.demo.quiz.Quiz;

public record QuizResponse(
        Long id,
        String titulo,
        String descricao,
        Privacidade privacidade,
        int totalPerguntas,
        int totalTentativas,
        String codigoSessaoAtiva
) {
    public static QuizResponse from(Quiz quiz) {
        return from(quiz, null);
    }

    public static QuizResponse from(Quiz quiz, String codigoSessaoAtiva) {
        int perguntas = quiz.getPerguntas() != null ? quiz.getPerguntas().size() : 0;
        int tentativas = quiz.getTentativas() != null ? quiz.getTentativas().size() : 0;
        return new QuizResponse(
                quiz.getId(),
                quiz.getTitulo(),
                quiz.getDescricao(),
                quiz.getPrivacidade(),
                perguntas,
                tentativas,
                codigoSessaoAtiva
        );
    }
}