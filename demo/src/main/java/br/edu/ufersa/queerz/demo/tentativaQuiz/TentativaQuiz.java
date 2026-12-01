package br.edu.ufersa.queerz.demo.tentativaQuiz;

import br.edu.ufersa.queerz.demo.quiz.Quiz;
import br.edu.ufersa.queerz.demo.usuario.Usuario;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Tentativa concluída de um quiz (individual ou de sessão) pertencente a um usuário autenticado.
 * Tentativas de convidados ficam apenas na HttpSession (TentativaPendente) até o login.
 */
@Entity
@Table(name = "tentativa_quiz")
public class TentativaQuiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pontuacao_final", nullable = false)
    private int pontuacaoFinal;

    /** Tempo total em MILISSEGUNDOS. */
    @Column(name = "tempo_total_gasto", nullable = false)
    private int tempoTotalGasto;

    @Column(name = "data_finalizacao", nullable = false)
    private LocalDateTime dataFinalizacao;

    @ManyToOne(optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @ManyToOne(optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @Column(name = "acertos", nullable = false)
    private int acertos;

    @Column(name = "total_perguntas", nullable = false)
    private int totalPerguntas;

    /** Apelido do participante (quando jogado em modo SESSAO). */
    @Column(name = "apelido", length = 20)
    private String apelido;

    @Enumerated(EnumType.STRING)
    @Column(name = "modo", nullable = false, length = 12)
    private ModoTentativa modo = ModoTentativa.INDIVIDUAL;

    public TentativaQuiz() {
    }

    public Long getId() {
        return id;
    }

    public int getPontuacaoFinal() {
        return pontuacaoFinal;
    }

    public void setPontuacaoFinal(int pontuacaoFinal) {
        this.pontuacaoFinal = pontuacaoFinal;
    }

    public int getTempoTotalGasto() {
        return tempoTotalGasto;
    }

    public void setTempoTotalGasto(int tempoTotalGasto) {
        this.tempoTotalGasto = tempoTotalGasto;
    }

    public LocalDateTime getDataFinalizacao() {
        return dataFinalizacao;
    }

    public void setDataFinalizacao(LocalDateTime dataFinalizacao) {
        this.dataFinalizacao = dataFinalizacao;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public Quiz getQuiz() {
        return quiz;
    }

    public void setQuiz(Quiz quiz) {
        this.quiz = quiz;
    }

    public int getAcertos() {
        return acertos;
    }

    public void setAcertos(int acertos) {
        this.acertos = acertos;
    }

    public int getTotalPerguntas() {
        return totalPerguntas;
    }

    public void setTotalPerguntas(int totalPerguntas) {
        this.totalPerguntas = totalPerguntas;
    }

    public String getApelido() {
        return apelido;
    }

    public void setApelido(String apelido) {
        this.apelido = apelido;
    }

    public ModoTentativa getModo() {
        return modo;
    }

    public void setModo(ModoTentativa modo) {
        this.modo = modo;
    }
}