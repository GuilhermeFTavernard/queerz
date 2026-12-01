package br.edu.ufersa.queerz.demo.quiz.dto;

import br.edu.ufersa.queerz.demo.quiz.Privacidade;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

public class QuizRequest {

        @NotBlank(message = "O título é obrigatório")
        @Size(min = 3, max = 150, message = "O título deve ter entre 3 e 150 caracteres")
        private String titulo;

        @Size(max = 500, message = "A descrição deve ter no máximo 500 caracteres")
        private String descricao;

        @NotNull(message = "A privacidade é obrigatória")
        private Privacidade privacidade;

        private List<PerguntaForm> perguntas = new ArrayList<>();

        public QuizRequest() {
        }

        public QuizRequest(String titulo, String descricao, Privacidade privacidade) {
                this.titulo = titulo;
                this.descricao = descricao;
                this.privacidade = privacidade;
        }

        public String getTitulo() { return titulo; }
        public void setTitulo(String titulo) { this.titulo = titulo; }

        public String getDescricao() { return descricao; }
        public void setDescricao(String descricao) { this.descricao = descricao; }

        public Privacidade getPrivacidade() { return privacidade; }
        public void setPrivacidade(Privacidade privacidade) { this.privacidade = privacidade; }

        public List<PerguntaForm> getPerguntas() { return perguntas; }
        public void setPerguntas(List<PerguntaForm> perguntas) { this.perguntas = perguntas; }

        public static class PerguntaForm {
                private Long id;
                private String enunciado;
                private Integer tempoResposta;
                private List<AlternativaForm> alternativas = new ArrayList<>();

                public Long getId() { return id; }
                public void setId(Long id) { this.id = id; }

                public String getEnunciado() { return enunciado; }
                public void setEnunciado(String enunciado) { this.enunciado = enunciado; }

                public Integer getTempoResposta() { return tempoResposta; }
                public void setTempoResposta(Integer tempoResposta) { this.tempoResposta = tempoResposta; }

                public List<AlternativaForm> getAlternativas() { return alternativas; }
                public void setAlternativas(List<AlternativaForm> alternativas) { this.alternativas = alternativas; }
        }

        public static class AlternativaForm {
                private Long id;
                private String texto;
                private boolean correta;

                public Long getId() { return id; }
                public void setId(Long id) { this.id = id; }

                public String getTexto() { return texto; }
                public void setTexto(String texto) { this.texto = texto; }

                public boolean isCorreta() { return correta; }
                public void setCorreta(boolean correta) { this.correta = correta; }
        }
}