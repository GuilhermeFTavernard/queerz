// demo/src/main/java/br/edu/ufersa/queerz/demo/sessaoQuiz/repository/SessaoQuizRepository.java
package br.edu.ufersa.queerz.demo.sessaoQuiz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SessaoQuizRepository extends JpaRepository<SessaoQuiz, Long> {

    Optional<SessaoQuiz> findByCodigoAndAtivoTrue(String codigo);

    Optional<SessaoQuiz> findByCodigo(String codigo);

    Optional<SessaoQuiz> findFirstByQuizIdAndAtivoTrueOrderByCriadoEmDesc(Long quizId);
    boolean existsByQuizId(Long quizId);
    boolean existsByCodigo(String codigo);
}