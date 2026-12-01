package br.edu.ufersa.queerz.demo.quiz;

import br.edu.ufersa.queerz.demo.pergunta.Pergunta;
import br.edu.ufersa.queerz.demo.shared.exception.BusinessRuleException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Correção compartilhada pelo jogo individual (TentativaQuiz) e pela sessão por PIN (SessaoQuiz).
 * O servidor SEMPRE calcula a nota: o cliente só informa o que marcou (e, no individual, o tempo,
 * que é validado antes — ver ValidacaoTempoDomainService).
 *
 * Valida pertencimento/duplicidade, conta acertos e pontua cada pergunta por velocidade
 * (PontuacaoDomainService). Pergunta sem resposta vale 0 e conta como erro. As perguntas são
 * percorridas por id crescente (ordem estável).
 */
@Service
public class CorrecaoQuizDomainService {

    private static final int RESUMO_ENUNCIADO = 80;

    private final PontuacaoDomainService pontuacaoDomainService;

    public CorrecaoQuizDomainService(PontuacaoDomainService pontuacaoDomainService) {
        this.pontuacaoDomainService = pontuacaoDomainService;
    }

    /**
     * Resposta em termos de domínio. {@code alternativaId} null = sem resposta;
     * {@code tempoMs} null = sem tempo informado (vale o tempo total da pergunta → bônus 0).
     */
    public record RespostaEscolhida(Long perguntaId, Long alternativaId, Long tempoMs) {
        public RespostaEscolhida(Long perguntaId, Long alternativaId) {
            this(perguntaId, alternativaId, null);
        }

        public RespostaEscolhida comTempo(Long novoTempoMs) {
            return new RespostaEscolhida(perguntaId, alternativaId, novoTempoMs);
        }
    }

    /** Detalhe de uma pergunta na revisão do resultado (enunciado resumido). */
    public record DetalheResposta(int ordem, Long perguntaId, String enunciado, Long alternativaId,
                                  boolean respondida, boolean acertou, long tempoMs, int pontos) {}

    public record Resultado(int acertos,
                            int totalPerguntas,
                            int pontosTotais,
                            int pontosMaximos,
                            int percentualAcertos,
                            long tempoTotalMs,
                            FaixaDesempenho faixa,
                            List<DetalheResposta> detalhes) {

        /** Compatibilidade: antes era o percentual; agora são os pontos totais. */
        public int pontuacao() {
            return pontosTotais;
        }

        public int erros() {
            return totalPerguntas - acertos;
        }
    }

    /** Pertencimento ao quiz, duplicidade e alternativa pertencente à pergunta. */
    public void validarRespostas(Quiz quiz, List<RespostaEscolhida> respostas) {
        Map<Long, Pergunta> perguntas = quiz.getPerguntas().stream()
                .collect(Collectors.toMap(Pergunta::getId, Function.identity()));

        Set<Long> jaRespondidas = new HashSet<>();
        for (RespostaEscolhida resposta : respostas) {
            Pergunta pergunta = perguntas.get(resposta.perguntaId());
            if (pergunta == null) {
                throw new BusinessRuleException(
                        "A pergunta #%d não pertence a este quiz".formatted(resposta.perguntaId()));
            }
            if (!jaRespondidas.add(resposta.perguntaId())) {
                throw new BusinessRuleException(
                        "A pergunta #%d foi respondida mais de uma vez".formatted(resposta.perguntaId()));
            }
            if (resposta.alternativaId() != null) {
                boolean pertence = pergunta.getAlternativas().stream()
                        .anyMatch(a -> a.getId().equals(resposta.alternativaId()));
                if (!pertence) {
                    throw new BusinessRuleException(
                            "A alternativa #%d não pertence à pergunta #%d"
                                    .formatted(resposta.alternativaId(), resposta.perguntaId()));
                }
            }
        }
    }

    public Resultado corrigir(Quiz quiz, List<RespostaEscolhida> respostas) {
        validarRespostas(quiz, respostas);

        Map<Long, RespostaEscolhida> porPergunta = respostas.stream()
                .collect(Collectors.toMap(RespostaEscolhida::perguntaId, Function.identity()));

        List<Pergunta> perguntas = quiz.getPerguntasOrdenadas();
        List<DetalheResposta> detalhes = new ArrayList<>(perguntas.size());
        int acertos = 0;
        int pontosTotais = 0;
        long tempoTotalMs = 0;

        for (int i = 0; i < perguntas.size(); i++) {
            Pergunta pergunta = perguntas.get(i);
            RespostaEscolhida resposta = porPergunta.get(pergunta.getId());

            long limiteMs = pergunta.getTempoResposta() * 1000L;
            Long alternativaId = resposta == null ? null : resposta.alternativaId();
            boolean respondida = alternativaId != null;
            boolean correta = respondida && pergunta.getAlternativas().stream()
                    .anyMatch(a -> a.getId().equals(alternativaId) && a.isCorreta());

            long tempoMs = (resposta == null || resposta.tempoMs() == null)
                    ? limiteMs
                    : Math.max(0, Math.min(resposta.tempoMs(), limiteMs));

            int pontos = pontuacaoDomainService.calcularPontos(correta, tempoMs, limiteMs);
            if (correta) {
                acertos++;
            }
            pontosTotais += pontos;
            tempoTotalMs += tempoMs;

            detalhes.add(new DetalheResposta(i + 1, pergunta.getId(), resumir(pergunta.getEnunciado()),
                    alternativaId, respondida, correta, tempoMs, pontos));
        }

        int total = perguntas.size();
        int percentual = pontuacaoDomainService.percentualAcertos(acertos, total);
        return new Resultado(acertos, total, pontosTotais, pontuacaoDomainService.pontosMaximos(total),
                percentual, tempoTotalMs, pontuacaoDomainService.faixa(percentual), List.copyOf(detalhes));
    }

    private String resumir(String enunciado) {
        if (enunciado == null) {
            return "";
        }
        String texto = enunciado.trim();
        return texto.length() <= RESUMO_ENUNCIADO ? texto : texto.substring(0, RESUMO_ENUNCIADO - 1) + "…";
    }
}
