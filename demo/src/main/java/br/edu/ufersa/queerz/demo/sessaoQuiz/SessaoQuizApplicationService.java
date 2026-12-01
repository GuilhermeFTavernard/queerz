package br.edu.ufersa.queerz.demo.sessaoQuiz;

import br.edu.ufersa.queerz.demo.quiz.CorrecaoQuizDomainService;
import br.edu.ufersa.queerz.demo.quiz.CorrecaoQuizDomainService.RespostaEscolhida;
import br.edu.ufersa.queerz.demo.quiz.CorrecaoQuizDomainService.Resultado;
import br.edu.ufersa.queerz.demo.quiz.Quiz;
import br.edu.ufersa.queerz.demo.quiz.QuizDomainService;
import br.edu.ufersa.queerz.demo.quiz.QuizRepository;
import br.edu.ufersa.queerz.demo.quiz.dto.QuizJogoResponse;
import br.edu.ufersa.queerz.demo.sessaoQuiz.dto.EntrarSessaoRequest;
import br.edu.ufersa.queerz.demo.sessaoQuiz.dto.SessaoResponse;
import br.edu.ufersa.queerz.demo.sessaoQuiz.dto.SubmeterRespostasRequest;
import br.edu.ufersa.queerz.demo.shared.exception.BusinessRuleException;
import br.edu.ufersa.queerz.demo.shared.exception.ForbiddenOperationException;
import br.edu.ufersa.queerz.demo.shared.exception.ResourceNotFoundException;
import br.edu.ufersa.queerz.demo.tentativaQuiz.TentativaQuizApplicationService;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.ResultadoResponse;
import br.edu.ufersa.queerz.demo.usuario.dto.UsuarioResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Casos de uso da sessão por PIN (Arquitetura Stateful via HttpSession).
 */
@Service
public class SessaoQuizApplicationService {

    public static final String ATTR_USUARIO_LOGADO = TentativaQuizApplicationService.ATTR_USUARIO_LOGADO;
    public static final String ATTR_SESSAO_CODIGO = "SESSAO_JOGO_CODIGO";
    public static final String ATTR_JOGADOR_APELIDO = "JOGADOR_APELIDO";

    private static final String MSG_PIN_INVALIDO = "PIN inválido ou sala encerrada.";

    private final SessaoQuizRepository sessaoQuizRepository;
    private final QuizRepository quizRepository;
    private final SessaoQuizDomainService sessaoDomainService;
    private final QuizDomainService quizDomainService;
    private final CorrecaoQuizDomainService correcaoQuizDomainService;
    private final TentativaQuizApplicationService tentativaQuizApplicationService;

    public SessaoQuizApplicationService(SessaoQuizRepository sessaoQuizRepository,
                                        QuizRepository quizRepository,
                                        SessaoQuizDomainService sessaoDomainService,
                                        QuizDomainService quizDomainService,
                                        CorrecaoQuizDomainService correcaoQuizDomainService,
                                        TentativaQuizApplicationService tentativaQuizApplicationService) {
        this.sessaoQuizRepository = sessaoQuizRepository;
        this.quizRepository = quizRepository;
        this.sessaoDomainService = sessaoDomainService;
        this.quizDomainService = quizDomainService;
        this.correcaoQuizDomainService = correcaoQuizDomainService;
        this.tentativaQuizApplicationService = tentativaQuizApplicationService;
    }

    // ---------------- Dono / Criador do Quiz ----------------

    @Transactional
    public SessaoResponse abrir(Long quizId, HttpServletRequest httpRequest) {
        UsuarioResponse logado = obterUsuarioLogado(httpRequest);

        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz", quizId));

        quizDomainService.garantirPodeEditar(quiz, logado);
        quizDomainService.garantirJogavel(quiz);

        SessaoQuiz sessao = new SessaoQuiz(quiz, sessaoDomainService.gerarCodigoUnico());
        sessaoQuizRepository.saveAndFlush(sessao);

        return SessaoResponse.from(sessao, List.of());
    }

    @Transactional
    public void encerrar(String codigo, HttpServletRequest httpRequest) {
        UsuarioResponse logado = obterUsuarioLogado(httpRequest);

        SessaoQuiz sessao = buscarSessao(codigo);
        quizDomainService.garantirPodeEditar(sessao.getQuiz(), logado);
        sessaoDomainService.garantirAtiva(sessao);

        sessao.encerrar();
        sessaoQuizRepository.save(sessao);
    }

    // ---------------- Jogadores / Participantes ----------------

    /** Entrada genérica (tela "Entrar na Sala"): o PIN define qual quiz será jogado. */
    @Transactional
    public SessaoResponse entrar(EntrarSessaoRequest request, HttpServletRequest httpRequest) {
        return entrar(request, null, httpRequest);
    }

    /**
     * Valida o PIN e abre a partida.
     * Quando {@code quizIdEsperado} é informado (fluxo "Jogar" na aba Explorar), o PIN também
     * precisa pertencer àquele quiz. A mensagem de erro é sempre a mesma para não vazar quais PINs existem.
     */
    @Transactional
    public SessaoResponse entrar(EntrarSessaoRequest request, Long quizIdEsperado, HttpServletRequest httpRequest) {
        SessaoQuiz sessao;
        try {
            sessao = buscarSessaoAtiva(request.codigoPin());
        } catch (ResourceNotFoundException | BusinessRuleException | IllegalArgumentException e) {
            throw new BusinessRuleException(MSG_PIN_INVALIDO);
        }

        if (quizIdEsperado != null && !sessao.getQuiz().getId().equals(quizIdEsperado)) {
            throw new BusinessRuleException(MSG_PIN_INVALIDO);
        }

        String apelido = request.apelido() != null ? request.apelido().trim() : "";
        sessaoDomainService.garantirApelidoValidoEDisponivel(sessao, apelido);

        sessao.adicionarParticipante(apelido);
        sessaoQuizRepository.save(sessao);

        HttpSession session = httpRequest.getSession(true);
        session.setAttribute(ATTR_SESSAO_CODIGO, sessao.getCodigo());
        session.setAttribute(ATTR_JOGADOR_APELIDO, apelido);

        return SessaoResponse.from(sessao, List.of());
    }

    @Transactional(readOnly = true)
    public QuizJogoResponse buscarQuiz(HttpServletRequest httpRequest) {
        SessaoQuiz sessao = recuperarSessaoDaRequisicao(httpRequest);
        quizDomainService.garantirJogavel(sessao.getQuiz());
        return QuizJogoResponse.from(sessao.getQuiz());
    }

    @Transactional
    public ResultadoResponse submeter(SubmeterRespostasRequest request, HttpServletRequest httpRequest) {
        SessaoQuiz sessao = recuperarSessaoDaRequisicao(httpRequest);
        Quiz quiz = sessao.getQuiz();
        quizDomainService.garantirJogavel(quiz);

        List<RespostaEscolhida> respostas = request.respostas() == null
                ? List.of()
                : request.respostas().stream()
                .map(r -> new RespostaEscolhida(r.perguntaId(), r.alternativaId()))
                .toList();

        correcaoQuizDomainService.validarRespostas(quiz, respostas);
        Resultado resultado = correcaoQuizDomainService.corrigir(quiz, respostas);

        HttpSession http = httpRequest.getSession(true);
        String apelido = http.getAttribute(ATTR_JOGADOR_APELIDO) instanceof String a ? a : null;

        ResultadoResponse response = tentativaQuizApplicationService.registrarResultadoSessao(
                quiz,
                resultado,
                apelido,
                sessao.getCodigo(),
                http
        );

        // Limpa apenas o estado da sala para impedir reenvio duplicado (mantém USUARIO_LOGADO e TENTATIVAS_PENDENTES)
        http.removeAttribute(ATTR_SESSAO_CODIGO);
        http.removeAttribute(ATTR_JOGADOR_APELIDO);

        return response;
    }

    // ---------------- Helpers de Estado e Busca ----------------

    private UsuarioResponse obterUsuarioLogado(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(ATTR_USUARIO_LOGADO) instanceof UsuarioResponse u) {
            return u;
        }
        throw new ForbiddenOperationException("Usuário não autenticado.");
    }

    private SessaoQuiz recuperarSessaoDaRequisicao(HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        if (session == null || !(session.getAttribute(ATTR_SESSAO_CODIGO) instanceof String codigo)) {
            throw new ForbiddenOperationException("Você não possui uma sessão de jogo ativa no momento.");
        }
        return buscarSessaoAtiva(codigo);
    }

    private SessaoQuiz buscarSessao(String codigo) {
        String pin = sessaoDomainService.normalizarCodigo(codigo);
        return sessaoQuizRepository.findByCodigo(pin)
                .orElseThrow(() -> new ResourceNotFoundException("Sessão com código " + pin + " não encontrada"));
    }

    private SessaoQuiz buscarSessaoAtiva(String codigo) {
        SessaoQuiz sessao = buscarSessao(codigo);
        sessaoDomainService.garantirAtiva(sessao);
        return sessao;
    }
}