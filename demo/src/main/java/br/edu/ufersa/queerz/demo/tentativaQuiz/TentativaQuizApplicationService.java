package br.edu.ufersa.queerz.demo.tentativaQuiz;

import br.edu.ufersa.queerz.demo.pergunta.Pergunta;
import br.edu.ufersa.queerz.demo.quiz.CorrecaoQuizDomainService;
import br.edu.ufersa.queerz.demo.quiz.CorrecaoQuizDomainService.DetalheResposta;
import br.edu.ufersa.queerz.demo.quiz.CorrecaoQuizDomainService.RespostaEscolhida;
import br.edu.ufersa.queerz.demo.quiz.CorrecaoQuizDomainService.Resultado;
import br.edu.ufersa.queerz.demo.quiz.Privacidade;
import br.edu.ufersa.queerz.demo.quiz.Quiz;
import br.edu.ufersa.queerz.demo.quiz.QuizDomainService;
import br.edu.ufersa.queerz.demo.quiz.QuizRepository;
import br.edu.ufersa.queerz.demo.shared.exception.ForbiddenOperationException;
import br.edu.ufersa.queerz.demo.shared.exception.ResourceNotFoundException;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.FinalizarTentativaRequest;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.RankingResponse;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.ResultadoResponse;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.TentativaPendente;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.TentativaResponse;
import br.edu.ufersa.queerz.demo.usuario.Usuario;
import br.edu.ufersa.queerz.demo.usuario.UsuarioRepository;
import br.edu.ufersa.queerz.demo.usuario.dto.UsuarioResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Casos de uso das tentativas de quiz: corrige respostas no servidor, persiste tentativas
 * de usuários autenticados, mantém tentativas de convidados na sessão HTTP e vincula ao
 * banco caso o convidado faça login posteriormente.
 */
@Service
public class TentativaQuizApplicationService {

    public static final String ATTR_USUARIO_LOGADO = "USUARIO_LOGADO";
    /** List&lt;TentativaPendente&gt; com tentativas de convidado desta sessão HTTP aguardando vínculo. */
    public static final String ATTR_TENTATIVAS_PENDENTES = "TENTATIVAS_PENDENTES";
    /** Prefixo de INICIO_PARTIDA_&lt;quizId&gt; = epoch ms em que o jogo individual foi servido. */
    public static final String ATTR_INICIO_PARTIDA_PREFIXO = "INICIO_PARTIDA_";

    private static final int MAX_PENDENTES = 50;

    private final TentativaQuizRepository tentativaQuizRepository;
    private final RespostaTentativaRepository respostaTentativaRepository;
    private final QuizRepository quizRepository;
    private final UsuarioRepository usuarioRepository;
    private final QuizDomainService quizDomainService;
    private final CorrecaoQuizDomainService correcaoQuizDomainService;
    private final ValidacaoTempoDomainService validacaoTempoDomainService;

    public TentativaQuizApplicationService(TentativaQuizRepository tentativaQuizRepository,
                                           RespostaTentativaRepository respostaTentativaRepository,
                                           QuizRepository quizRepository,
                                           UsuarioRepository usuarioRepository,
                                           QuizDomainService quizDomainService,
                                           CorrecaoQuizDomainService correcaoQuizDomainService,
                                           ValidacaoTempoDomainService validacaoTempoDomainService) {
        this.tentativaQuizRepository = tentativaQuizRepository;
        this.respostaTentativaRepository = respostaTentativaRepository;
        this.quizRepository = quizRepository;
        this.usuarioRepository = usuarioRepository;
        this.quizDomainService = quizDomainService;
        this.correcaoQuizDomainService = correcaoQuizDomainService;
        this.validacaoTempoDomainService = validacaoTempoDomainService;
    }

    // ---------------- Início da partida (antifraude de tempo) ----------------

    /** Chamado ao servir GET /quizzes/{id}/jogar: grava o instante de início na sessão HTTP. */
    public void registrarInicioPartida(Long quizId, HttpServletRequest httpRequest) {
        httpRequest.getSession(true)
                .setAttribute(ATTR_INICIO_PARTIDA_PREFIXO + quizId, System.currentTimeMillis());
    }

    /** Finaliza o quiz: persiste no banco se estiver logado, ou guarda na sessão HTTP se for convidado. */
    @Transactional
    public TentativaResponse finalizar(FinalizarTentativaRequest request, HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(true);
        UsuarioResponse logado = usuarioLogadoOuNull(session);
        Registro r = registrar(request, session, logado);
        return TentativaResponse.from(r.tentativa());
    }

    // ---------------- Registro vindo de Sessão por PIN ----------------

    /**
     * Persiste a tentativa da sessão por PIN no banco (se logado) ou guarda como TentativaPendente
     * na HttpSession (se convidado), devolvendo o ResultadoResponse unificado para a tela de resultado.
     */
    @Transactional
    public ResultadoResponse registrarResultadoSessao(Quiz quiz,
                                                      Resultado resultado,
                                                      String apelido,
                                                      String codigoSessao,
                                                      HttpSession session) {
        UsuarioResponse logado = usuarioLogadoOuNull(session);
        TentativaQuiz tentativa = persistirOuGuardarPendente(
                quiz,
                resultado,
                logado,
                apelido,
                ModoTentativa.SESSAO, // confirme o nome da constante no seu enum ModoTentativa
                session
        );

        boolean elegivel = tentativa.getUsuario() != null;
        Integer posicaoGeral = elegivel
                ? calcularPosicaoNoRanking(quiz.getId(), tentativa.getUsuario().getId())
                : null;
        String nomeExibicao = (apelido != null && !apelido.isBlank())
                ? apelido
                : (elegivel ? tentativa.getUsuario().getNome() : null);

        return ResultadoResponse.from(
                quiz.getId(),
                tentativa.getId(),
                nomeExibicao,
                resultado,
                codigoSessao,
                elegivel,
                posicaoGeral,
                null
        );
    }

    private record Registro(TentativaQuiz tentativa, Resultado resultado, Quiz quiz) {}

    private Registro registrar(FinalizarTentativaRequest request, HttpSession session, UsuarioResponse logado) {
        Quiz quiz = buscarQuiz(request.quizId());
        if (logado != null) {
            quizDomainService.garantirPodeVisualizar(quiz, logado);
        } else if (quiz.getPrivacidade() != Privacidade.PUBLICO) {
            throw new ForbiddenOperationException("Este quiz é privado e exige login ou código PIN para jogar.");
        }
        quizDomainService.garantirJogavel(quiz);

        Long inicio = consumirInicioPartida(session, quiz.getId());
        List<RespostaEscolhida> respostas = prepararRespostas(quiz, request, inicio);
        Resultado resultado = correcaoQuizDomainService.corrigir(quiz, respostas);

        TentativaQuiz tentativa = persistirOuGuardarPendente(
                quiz,
                resultado,
                logado,
                null,
                ModoTentativa.INDIVIDUAL,
                session
        );

        return new Registro(tentativa, resultado, quiz);
    }

    private TentativaQuiz persistirOuGuardarPendente(Quiz quiz,
                                                     Resultado resultado,
                                                     UsuarioResponse logado,
                                                     String apelido,
                                                     ModoTentativa modo,
                                                     HttpSession session) {
        Usuario usuario = null;
        if (logado != null) {
            usuario = usuarioRepository.findById(logado.id())
                    .orElseThrow(() -> new ResourceNotFoundException("Usuário", logado.id()));
        }

        int tempoTotalGasto = (int) Math.min(resultado.tempoTotalMs(), Integer.MAX_VALUE);
        LocalDateTime agora = LocalDateTime.now();

        TentativaQuiz tentativa = new TentativaQuiz();
        tentativa.setUsuario(usuario);
        tentativa.setQuiz(quiz);
        tentativa.setApelido(apelido);
        tentativa.setModo(modo);
        tentativa.setPontuacaoFinal(resultado.pontosTotais());
        tentativa.setAcertos(resultado.acertos());
        tentativa.setTotalPerguntas(resultado.totalPerguntas());
        tentativa.setTempoTotalGasto(tempoTotalGasto);
        tentativa.setDataFinalizacao(agora);

        List<RespostaTentativa> linhasResposta = criarLinhasResposta(tentativa, resultado);

        if (usuario != null) {
            tentativa = tentativaQuizRepository.save(tentativa);
            respostaTentativaRepository.saveAll(linhasResposta);
        } else {
            TentativaPendente pendente = new TentativaPendente(
                    quiz.getId(),
                    apelido,
                    modo,
                    resultado.pontosTotais(),
                    resultado.acertos(),
                    resultado.totalPerguntas(),
                    tempoTotalGasto,
                    agora,
                    linhasResposta
            );
            registrarPendenteNaSessao(session, pendente);
        }

        return tentativa;
    }
    /**
     * Valida as respostas e ajusta os tempos informados pelo cliente (regra 3.2): limita a
     * [0, tempo da pergunta], reescala se o cliente "reportou mais rápido que o real" e usa o
     * tempo máximo quando não há início registrado na sessão.
     */
    private List<RespostaEscolhida> prepararRespostas(Quiz quiz, FinalizarTentativaRequest request, Long inicio) {
        List<RespostaEscolhida> brutas = request.respostas() == null
                ? List.of()
                : request.respostas().stream()
                .map(r -> new RespostaEscolhida(r.perguntaId(), r.alternativaId(), r.tempoMs()))
                .toList();

        correcaoQuizDomainService.validarRespostas(quiz, brutas);

        Map<Long, Long> limites = new HashMap<>();
        for (Pergunta p : quiz.getPerguntas()) {
            limites.put(p.getId(), p.getTempoResposta() * 1000L);
        }

        Set<Long> respondidas = new HashSet<>();
        List<Long> reportados = new ArrayList<>(brutas.size());
        List<Long> limitesDasRespostas = new ArrayList<>(brutas.size());
        for (RespostaEscolhida r : brutas) {
            respondidas.add(r.perguntaId());
            reportados.add(r.tempoMs());
            limitesDasRespostas.add(limites.get(r.perguntaId()));
        }
        long somaAusentes = limites.entrySet().stream()
                .filter(e -> !respondidas.contains(e.getKey()))
                .mapToLong(Map.Entry::getValue)
                .sum();

        List<Long> ajustados = validacaoTempoDomainService.ajustar(reportados, limitesDasRespostas,
                somaAusentes, quiz.getPerguntas().size(), inicio, System.currentTimeMillis());

        List<RespostaEscolhida> finais = new ArrayList<>(brutas.size());
        for (int i = 0; i < brutas.size(); i++) {
            finais.add(brutas.get(i).comTempo(ajustados.get(i)));
        }
        return finais;
    }

    private List<RespostaTentativa> criarLinhasResposta(TentativaQuiz tentativa, Resultado resultado) {
        List<RespostaTentativa> linhas = new ArrayList<>(resultado.detalhes().size());
        for (DetalheResposta d : resultado.detalhes()) {
            RespostaTentativa linha = new RespostaTentativa();
            linha.setTentativa(tentativa);
            linha.setOrdem(d.ordem());
            linha.setPerguntaId(d.perguntaId());
            linha.setAlternativaId(d.alternativaId());
            linha.setEnunciado(d.enunciado());
            linha.setCorreta(d.acertou());
            linha.setTempoMs((int) Math.min(d.tempoMs(), Integer.MAX_VALUE));
            linha.setPontos(d.pontos());
            linhas.add(linha);
        }
        return linhas;
    }

    // ---------------- Vínculo convidado → usuário ----------------

    @Transactional
    public int vincularPendentes(HttpSession session, Long usuarioId) {
        if (session == null) {
            return 0;
        }
        Object attr = session.getAttribute(ATTR_TENTATIVAS_PENDENTES);
        session.removeAttribute(ATTR_TENTATIVAS_PENDENTES);

        if (usuarioId == null || !(attr instanceof List<?> bruto) || bruto.isEmpty()) {
            return 0;
        }

        Usuario usuario = usuarioRepository.findById(usuarioId).orElse(null);
        if (usuario == null) {
            return 0;
        }

        int totalVinculadas = 0;

        for (Object item : bruto) {
            if (item instanceof TentativaPendente pendente) {
                Quiz quiz = quizRepository.findById(pendente.quizId()).orElse(null);
                if (quiz == null) {
                    continue;
                }

                TentativaQuiz tentativa = new TentativaQuiz();
                tentativa.setQuiz(quiz);
                tentativa.setUsuario(usuario);
                tentativa.setApelido(pendente.apelido());
                tentativa.setModo(pendente.modo());
                tentativa.setPontuacaoFinal(pendente.pontuacaoFinal());
                tentativa.setAcertos(pendente.acertos());
                tentativa.setTotalPerguntas(pendente.totalPerguntas());
                tentativa.setTempoTotalGasto((int) Math.min(pendente.tempoTotalGasto(), Integer.MAX_VALUE));
                tentativa.setDataFinalizacao(pendente.dataFinalizacao());

                TentativaQuiz tentativaSalva = tentativaQuizRepository.save(tentativa);

                if (pendente.respostas() != null && !pendente.respostas().isEmpty()) {
                    List<RespostaTentativa> respostas = pendente.respostas().stream()
                            .map(r -> {
                                RespostaTentativa rt = new RespostaTentativa();
                                rt.setTentativa(tentativaSalva);
                                rt.setOrdem(r.getOrdem());
                                rt.setPerguntaId(r.getPerguntaId());
                                rt.setAlternativaId(r.getAlternativaId());
                                rt.setEnunciado(r.getEnunciado());
                                rt.setCorreta(r.isCorreta());
                                rt.setTempoMs(r.getTempoMs());
                                rt.setPontos(r.getPontos());
                                return rt;
                            })
                            .toList();

                    respostaTentativaRepository.saveAll(respostas);
                }

                totalVinculadas++;
            }
        }

        return totalVinculadas;
    }

    @SuppressWarnings("unchecked")
    public void registrarPendenteNaSessao(HttpSession session, TentativaPendente pendente) {
        List<TentativaPendente> pendentes =
                (List<TentativaPendente>) session.getAttribute(ATTR_TENTATIVAS_PENDENTES);

        if (pendentes == null) {
            pendentes = new ArrayList<>();
        }

        pendentes.removeIf(t -> t.quizId().equals(pendente.quizId())
                && t.dataFinalizacao().equals(pendente.dataFinalizacao()));

        if (pendentes.size() >= MAX_PENDENTES) {
            pendentes.remove(0);
        }
        pendentes.add(pendente);

        session.setAttribute(ATTR_TENTATIVAS_PENDENTES, pendentes);
    }

    // ---------------- Ranking --------------------

    /**
     * Ranking público de um quiz. Quiz privado só é visível ao dono/ADMIN
     * (para os demais responde como "não encontrado").
     */
    @Transactional(readOnly = true)
    public RankingResponse buscarRanking(Long quizId, HttpSession session) {
        Quiz quiz = buscarQuiz(quizId);
        quizDomainService.garantirPodeVisualizar(quiz, usuarioLogadoOuNull(session));

        List<TentativaResponse> itens = tentativaQuizRepository
                .buscarRankingPorQuiz(quizId)
                .stream()
                .map(TentativaResponse::from)
                .toList();

        return new RankingResponse(quiz.getId(), quiz.getTitulo(), itens);
    }

    // ---------------- Histórico ----------------

    @Transactional(readOnly = true)
    public List<TentativaResponse> listarMinhas(HttpServletRequest httpRequest) {
        UsuarioResponse logado = obterUsuarioLogado(httpRequest);

        return tentativaQuizRepository.findByUsuarioIdOrderByDataFinalizacaoDesc(logado.id())
                .stream()
                .map(TentativaResponse::from)
                .toList();
    }

    /**
     * Conclui o jogo individual para o fluxo web (sessao/resultado):
     * - Logado: persiste no banco e calcula a posição no ranking via TentativaQuizRepository.
     * - Convidado: mantém apenas em TentativaPendente na HttpSession, sem gravar no banco.
     */
    @Transactional
    public ResultadoResponse finalizarIndividual(FinalizarTentativaRequest request, HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(true);
        UsuarioResponse logado = usuarioLogadoOuNull(session);

        Registro r = registrar(request, session, logado);

        boolean elegivel = r.tentativa().getUsuario() != null;
        String apelido = elegivel ? r.tentativa().getUsuario().getNome() : null;
        Integer posicaoGeral = elegivel
                ? calcularPosicaoNoRanking(r.quiz().getId(), r.tentativa().getUsuario().getId())
                : null;

        return ResultadoResponse.from(
                r.quiz().getId(),
                r.tentativa().getId(), // null para convidado (não persistido no banco)
                apelido,
                r.resultado(),
                null,
                elegivel,
                posicaoGeral,
                null
        );
    }

    private Integer calcularPosicaoNoRanking(Long quizId, Long usuarioId) {
        List<TentativaQuiz> ranking = tentativaQuizRepository.buscarRankingPorQuiz(quizId);
        for (int i = 0; i < ranking.size(); i++) {
            Usuario u = ranking.get(i).getUsuario();
            if (u != null && u.getId().equals(usuarioId)) {
                return i + 1;
            }
        }
        return null;
    }

    // ---------------- Helpers ----------------

    private UsuarioResponse obterUsuarioLogado(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        UsuarioResponse logado = usuarioLogadoOuNull(session);
        if (logado == null) {
            throw new ForbiddenOperationException("Usuário não autenticado. Faça login para continuar.");
        }
        return logado;
    }

    private UsuarioResponse usuarioLogadoOuNull(HttpSession session) {
        if (session != null && session.getAttribute(ATTR_USUARIO_LOGADO) instanceof UsuarioResponse u) {
            return u;
        }
        return null;
    }

    private Quiz buscarQuiz(Long id) {
        return quizRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz", id));
    }

    /** Lê e descarta o início da partida (uso único). */
    private Long consumirInicioPartida(HttpSession session, Long quizId) {
        String chave = ATTR_INICIO_PARTIDA_PREFIXO + quizId;
        Object valor = session.getAttribute(chave);
        session.removeAttribute(chave);
        return valor instanceof Long l ? l : null;
    }}