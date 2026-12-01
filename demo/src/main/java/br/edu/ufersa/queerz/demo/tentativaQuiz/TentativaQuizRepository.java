package br.edu.ufersa.queerz.demo.tentativaQuiz;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TentativaQuizRepository extends JpaRepository<TentativaQuiz, Long> {

    List<TentativaQuiz> findByUsuarioIdOrderByDataFinalizacaoDesc(Long usuarioId);

    boolean existsByQuizId(Long quizId);

    boolean existsByQuizIdAndUsuarioId(Long quizId, Long usuarioId);

    /**
     * Retorna o ranking do quiz considerando apenas a primeira tentativa enviada
     * por cada usuário autenticado.
     * Ordenação: maior pontuação, menor tempo gasto, envio mais antigo e menor ID.
     */
    @Query("""
        SELECT t
        FROM TentativaQuiz t
        JOIN FETCH t.usuario
        WHERE t.quiz.id = :quizId
          AND NOT EXISTS (
              SELECT 1
              FROM TentativaQuiz t2
              WHERE t2.quiz.id = :quizId
                AND t2.usuario.id = t.usuario.id
                AND (
                    t2.dataFinalizacao < t.dataFinalizacao
                    OR (t2.dataFinalizacao = t.dataFinalizacao AND t2.id < t.id)
                )
          )
        ORDER BY t.pontuacaoFinal DESC, t.tempoTotalGasto ASC, t.dataFinalizacao ASC, t.id ASC
    """)
    List<TentativaQuiz> buscarRankingPorQuiz(@Param("quizId") Long quizId);
}