// demo/src/main/java/br/edu/ufersa/queerz/demo/quiz/QuizApplicationService.java
package br.edu.ufersa.queerz.demo.quiz;

import br.edu.ufersa.queerz.demo.alternativa.Alternativa;
import br.edu.ufersa.queerz.demo.alternativa.AlternativaRepository;
import br.edu.ufersa.queerz.demo.alternativa.dto.AlternativaRequest;
import br.edu.ufersa.queerz.demo.pergunta.Pergunta;
import br.edu.ufersa.queerz.demo.pergunta.PerguntaRepository;
import br.edu.ufersa.queerz.demo.pergunta.dto.PerguntaRequest;
import br.edu.ufersa.queerz.demo.pergunta.dto.PerguntaResponse;
import br.edu.ufersa.queerz.demo.quiz.dto.QuizDetalheResponse;
import br.edu.ufersa.queerz.demo.quiz.dto.QuizRequest;
import br.edu.ufersa.queerz.demo.quiz.dto.QuizResponse;
import br.edu.ufersa.queerz.demo.quiz.mapper.QuizMapper;
import br.edu.ufersa.queerz.demo.sessaoQuiz.SessaoQuiz;
import br.edu.ufersa.queerz.demo.sessaoQuiz.SessaoQuizRepository;
import br.edu.ufersa.queerz.demo.shared.exception.ForbiddenOperationException;
import br.edu.ufersa.queerz.demo.shared.exception.ResourceNotFoundException;
import br.edu.ufersa.queerz.demo.usuario.Usuario;
import br.edu.ufersa.queerz.demo.usuario.UsuarioRepository;
import br.edu.ufersa.queerz.demo.usuario.dto.UsuarioResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class QuizApplicationService {

    public static final String ATTR_USUARIO_LOGADO = "USUARIO_LOGADO";

    private final QuizRepository quizRepository;
    private final UsuarioRepository usuarioRepository;
    private final QuizDomainService quizDomainService;
    private final QuizMapper quizMapper;
    private final HttpServletRequest httpRequest;
    private final PerguntaRepository perguntaRepository;
    private final AlternativaRepository alternativaRepository;
    private final SessaoQuizRepository sessaoQuizRepository;

    public QuizApplicationService(QuizRepository quizRepository,
                                  UsuarioRepository usuarioRepository,
                                  QuizDomainService quizDomainService,
                                  QuizMapper quizMapper,
                                  HttpServletRequest httpRequest,
                                  PerguntaRepository perguntaRepository,
                                  AlternativaRepository alternativaRepository,
                                  SessaoQuizRepository sessaoQuizRepository) {
        this.quizRepository = quizRepository;
        this.usuarioRepository = usuarioRepository;
        this.quizDomainService = quizDomainService;
        this.quizMapper = quizMapper;
        this.httpRequest = httpRequest;
        this.perguntaRepository = perguntaRepository;
        this.alternativaRepository = alternativaRepository;
        this.sessaoQuizRepository = sessaoQuizRepository;
    }

    // ---------------- Operações CRUD do Quiz ----------------


    @Transactional
    public QuizResponse criar(QuizRequest request, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        quizDomainService.garantirTituloDisponivel(logado.id(), request.getTitulo().trim(), null);

        Usuario criador = usuarioRepository.findById(logado.id())
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", logado.id()));

        Quiz quiz = quizMapper.toEntity(request, criador);
        aplicarPerguntas(quiz, request.getPerguntas());

        return QuizResponse.from(quizRepository.save(quiz));
    }

    @Transactional
    public QuizResponse atualizar(Long id, QuizRequest request, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        Quiz quiz = buscarEntidade(id);

        quizDomainService.garantirPodeEditar(quiz, logado);
        quizDomainService.garantirTituloDisponivel(quiz.getCriador().getId(), request.getTitulo().trim(), id);

        quizMapper.updateEntity(request, quiz);
        aplicarPerguntas(quiz, request.getPerguntas());

        return QuizResponse.from(quizRepository.save(quiz));
    }

    @Transactional
    public QuizResponse atualizar(Long id, QuizRequest request) {
        return atualizar(id, request, this.httpRequest);
    }

    @Transactional
    public void remover(Long id, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        Quiz quiz = buscarEntidade(id);

        quizDomainService.garantirPodeEditar(quiz, logado);
        quizDomainService.garantirPodeExcluir(quiz);

        quizRepository.delete(quiz);
        quizRepository.flush();
    }

    @Transactional
    public void remover(Long id) {
        remover(id, this.httpRequest);
    }

    @Transactional(readOnly = true)
    public QuizResponse buscarPorId(Long id, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        Quiz quiz = buscarEntidade(id);

        quizDomainService.garantirPodeEditar(quiz, logado);
        return QuizResponse.from(quiz, buscarCodigoSessaoAtiva(quiz.getId()));
    }

    @Transactional(readOnly = true)
    public QuizResponse buscarPorId(Long id) {
        return buscarPorId(id, this.httpRequest);
    }

    @Transactional(readOnly = true)
    public QuizDetalheResponse buscarPorIdComPerguntas(Long id, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        Quiz quiz = buscarEntidade(id);

        quizDomainService.garantirPodeEditar(quiz, logado);
        return QuizDetalheResponse.from(quiz);
    }

    @Transactional(readOnly = true)
    public QuizDetalheResponse buscarPorIdComPerguntas(Long id) {
        return buscarPorIdComPerguntas(id, this.httpRequest);
    }

    @Transactional(readOnly = true)
    public List<QuizResponse> listarPublicos(String busca) {
        return quizRepository
                .findByPrivacidadeAndTituloContainingIgnoreCaseOrderByTituloAsc(Privacidade.PUBLICO, termo(busca))
                .stream()
                .map(QuizResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<QuizResponse> listarMeus(String busca, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        return quizRepository
                .findByCriadorIdAndTituloContainingIgnoreCaseOrderByTituloAsc(logado.id(), termo(busca))
                .stream()
                .map(quiz -> QuizResponse.from(quiz, buscarCodigoSessaoAtiva(quiz.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<QuizResponse> listarTodos(String busca) {
        return quizRepository
                .findByTituloContainingIgnoreCaseOrderByTituloAsc(termo(busca))
                .stream()
                .map(QuizResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<QuizResponse> listarMeus(String busca) {
        return listarMeus(busca, this.httpRequest);
    }

    // ---------------- Gerenciamento de Perguntas ----------------

    @Transactional(readOnly = true)
    public PerguntaResponse buscarPergunta(Long quizId, Long perguntaId, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        Quiz quiz = buscarEntidade(quizId);
        quizDomainService.garantirPodeEditar(quiz, logado);

        Pergunta pergunta = localizarPergunta(quiz, perguntaId);
        return PerguntaResponse.from(pergunta);
    }

    @Transactional
    public void atualizarPergunta(Long quizId, Long perguntaId, PerguntaRequest request, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        Quiz quiz = buscarEntidade(quizId);
        quizDomainService.garantirPodeEditar(quiz, logado);

        Pergunta pergunta = localizarPergunta(quiz, perguntaId);
        pergunta.setEnunciado(request.enunciado().trim());
        pergunta.setTempoResposta(request.tempoResposta());

        perguntaRepository.save(pergunta);
    }

    // ---------------- Gerenciamento de Alternativas ----------------

    @Transactional
    public void adicionarAlternativa(Long perguntaId, AlternativaRequest request, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);

        Pergunta pergunta = perguntaRepository.findById(perguntaId)
                .orElseThrow(() -> new ResourceNotFoundException("Pergunta", perguntaId));

        quizDomainService.garantirPodeEditar(pergunta.getQuiz(), logado);

        Alternativa alternativa = new Alternativa();
        alternativa.setTexto(request.texto().trim());
        alternativa.setCorreta(request.correta());
        pergunta.getAlternativas().add(alternativa); // garante vínculo na coleção da pergunta

        alternativaRepository.save(alternativa);
    }

    @Transactional
    public void atualizarAlternativa(Long quizId, Long perguntaId, Long alternativaId, AlternativaRequest request, HttpServletRequest req) {
        UsuarioResponse logado = obterUsuarioResponseDaSessao(req);
        Quiz quiz = buscarEntidade(quizId);
        quizDomainService.garantirPodeEditar(quiz, logado);

        Pergunta pergunta = localizarPergunta(quiz, perguntaId);
        Alternativa alternativa = pergunta.localizarAlternativa(alternativaId);

        alternativa.setTexto(request.texto().trim());
        alternativa.setCorreta(request.correta());

        alternativaRepository.save(alternativa);
    }

    // ---------------- Helpers Internos ----------------

    private String buscarCodigoSessaoAtiva(Long quizId) {
        return sessaoQuizRepository
                .findFirstByQuizIdAndAtivoTrueOrderByCriadoEmDesc(quizId)
                .map(SessaoQuiz::getCodigo)
                .orElse(null);
    }

    private UsuarioResponse obterUsuarioResponseDaSessao(HttpServletRequest req) {
        HttpServletRequest requestEfetiva = req != null ? req : this.httpRequest;
        HttpSession session = requestEfetiva.getSession(false);

        if (session == null) {
            throw new ForbiddenOperationException("Sessão inexistente ou expirada. Realize o login novamente.");
        }

        Object usuarioObj = session.getAttribute(ATTR_USUARIO_LOGADO);
        if (usuarioObj instanceof UsuarioResponse response) {
            return response;
        }

        Long usuarioId = (Long) session.getAttribute("USUARIO_LOGADO_ID");
        if (usuarioId != null) {
            Usuario usuario = usuarioRepository.findById(usuarioId)
                    .orElseThrow(() -> new ResourceNotFoundException("Usuário", usuarioId));
            return UsuarioResponse.from(usuario);
        }

        throw new ForbiddenOperationException("Usuário não autenticado. Realize o login para continuar.");
    }

    private Quiz buscarEntidade(Long id) {
        return quizRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz", id));
    }

    private Pergunta localizarPergunta(Quiz quiz, Long perguntaId) {
        return quiz.getPerguntas().stream()
                .filter(p -> p.getId() != null && p.getId().equals(perguntaId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Pergunta", perguntaId));
    }

    private String termo(String busca) {
        return busca == null ? "" : busca.trim();
    }

    private void aplicarPerguntas(Quiz quiz, List<QuizRequest.PerguntaForm> perguntasForm) {
        if (perguntasForm == null || perguntasForm.isEmpty()) {
            throw new IllegalArgumentException("O quiz precisa ter pelo menos 1 pergunta.");
        }

        quiz.getPerguntas().clear();

        for (int i = 0; i < perguntasForm.size(); i++) {
            QuizRequest.PerguntaForm pForm = perguntasForm.get(i);

            if (pForm.getEnunciado() == null || pForm.getEnunciado().isBlank()) {
                throw new IllegalArgumentException("O enunciado da Pergunta " + (i + 1) + " é obrigatório.");
            }

            List<QuizRequest.AlternativaForm> altsForm = pForm.getAlternativas();
            if (altsForm == null || altsForm.size() < 2) {
                throw new IllegalArgumentException("A Pergunta " + (i + 1) + " precisa ter pelo menos 2 alternativas.");
            }

            long qtdCorretas = altsForm.stream().filter(QuizRequest.AlternativaForm::isCorreta).count();
            if (qtdCorretas != 1) {
                throw new IllegalArgumentException("A Pergunta " + (i + 1) + " deve ter exatamente 1 alternativa correta.");
            }

            Pergunta pergunta = new Pergunta();
            pergunta.setEnunciado(pForm.getEnunciado().trim());
            pergunta.setTempoResposta(pForm.getTempoResposta() != null ? pForm.getTempoResposta() : 30);
            pergunta.setQuiz(quiz);

            for (QuizRequest.AlternativaForm aForm : altsForm) {
                if (aForm.getTexto() == null || aForm.getTexto().isBlank()) {
                    throw new IllegalArgumentException("Todas as alternativas da Pergunta " + (i + 1) + " devem ter texto.");
                }
                Alternativa alt = new Alternativa();
                alt.setTexto(aForm.getTexto().trim());
                alt.setCorreta(aForm.isCorreta());
                pergunta.getAlternativas().add(alt);
            }

            quiz.getPerguntas().add(pergunta);
        }
    }
}