package br.edu.ufersa.queerz.demo.sessaoQuiz;

import br.edu.ufersa.queerz.demo.quiz.Privacidade;
import br.edu.ufersa.queerz.demo.quiz.Quiz;
import br.edu.ufersa.queerz.demo.quiz.QuizRepository;
import br.edu.ufersa.queerz.demo.quiz.dto.QuizJogoResponse;
import br.edu.ufersa.queerz.demo.sessaoQuiz.dto.EntrarSessaoRequest;
import br.edu.ufersa.queerz.demo.sessaoQuiz.dto.SessaoResponse;
import br.edu.ufersa.queerz.demo.sessaoQuiz.dto.SubmeterRespostasRequest;
import br.edu.ufersa.queerz.demo.shared.exception.BusinessRuleException;
import br.edu.ufersa.queerz.demo.shared.exception.ForbiddenOperationException;
import br.edu.ufersa.queerz.demo.shared.exception.ResourceNotFoundException;
import br.edu.ufersa.queerz.demo.tentativaQuiz.TentativaQuizApplicationService;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.FinalizarTentativaRequest;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.RespostaRequest;
import br.edu.ufersa.queerz.demo.tentativaQuiz.dto.ResultadoResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Controller
public class SessaoQuizController {

    private final SessaoQuizApplicationService sessaoQuizApplicationService;
    private final TentativaQuizApplicationService tentativaQuizApplicationService;
    private final QuizRepository quizRepository;

    public SessaoQuizController(SessaoQuizApplicationService sessaoQuizApplicationService,
                                TentativaQuizApplicationService tentativaQuizApplicationService,
                                QuizRepository quizRepository) {
        this.sessaoQuizApplicationService = sessaoQuizApplicationService;
        this.tentativaQuizApplicationService = tentativaQuizApplicationService;
        this.quizRepository = quizRepository;
    }

    // Jogar um quiz pelo código PIN (acesso inicial)
    @GetMapping("/sessaoQuiz")
    public String exibirTelaPin(Model model) {
        if (!model.containsAttribute("entrarSessaoRequest")) {
            model.addAttribute("entrarSessaoRequest", new EntrarSessaoRequest("", ""));
        }
        return "sessao/entrar-pin";
    }

    // Tela de PIN vinculada a um quiz específico (vem do botão "Jogar" da aba Explorar)
    @GetMapping("/quizzes/{id}/pin")
    @Transactional(readOnly = true)
    public String exibirTelaPinDoQuiz(@PathVariable("id") Long id,
                                      Model model,
                                      RedirectAttributes redirectAttributes) {
        Quiz quiz = quizRepository.findById(id).orElse(null);
        if (quiz == null) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Quiz não encontrado.");
            return "redirect:/quizzes";
        }

        // Quiz público não precisa de PIN
        if (quiz.getPrivacidade() == Privacidade.PUBLICO) {
            return "redirect:/quizzes/" + id + "/jogar";
        }

        if (!model.containsAttribute("entrarSessaoRequest")) {
            model.addAttribute("entrarSessaoRequest", new EntrarSessaoRequest("", ""));
        }
        model.addAttribute("quizId", quiz.getId());
        model.addAttribute("quizTitulo", quiz.getTitulo());
        return "sessao/entrar-pin";
    }

    // Valida o PIN, guarda o estado na HttpSession e encaminha para a sala do quiz.
    // Se vier quizId (fluxo da aba Explorar), o PIN precisa pertencer àquele quiz.
    @PostMapping("/sessaoQuiz")
    public String entrarPeloCodigo(@ModelAttribute EntrarSessaoRequest request,
                                   @RequestParam(value = "quizId", required = false) Long quizId,
                                   HttpServletRequest httpRequest,
                                   RedirectAttributes redirectAttributes) {
        try {
            SessaoResponse sessao = sessaoQuizApplicationService.entrar(request, quizId, httpRequest);
            return "redirect:/sala/" + sessao.codigo();
        } catch (BusinessRuleException | ResourceNotFoundException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
            return quizId != null ? "redirect:/quizzes/" + quizId + "/pin" : "redirect:/sessaoQuiz";
        }
    }

    // Exibição da sala síncrona lendo a sessão ativa na HttpSession
    @GetMapping("/sala/{codigo}")
    public String salaAoVivo(@PathVariable("codigo") String codigo,
                             HttpServletRequest httpRequest,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        try {
            QuizJogoResponse quiz = sessaoQuizApplicationService.buscarQuiz(httpRequest);
            HttpSession session = httpRequest.getSession(false);
            String apelido = session != null
                    ? (String) session.getAttribute(SessaoQuizApplicationService.ATTR_JOGADOR_APELIDO)
                    : null;

            model.addAttribute("codigo", codigo);
            model.addAttribute("apelido", apelido);
            model.addAttribute("quiz", quiz);
            return "sessao/jogar";
        } catch (ForbiddenOperationException | ResourceNotFoundException | BusinessRuleException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
            return "redirect:/sessaoQuiz";
        }
    }

    // Submeter respostas da sessão síncrona
    @PostMapping("/sala/{codigo}/submeter")
    public String submeterSessaoAoVivo(@PathVariable("codigo") String codigo,
                                       @ModelAttribute SubmeterRespostasRequest request,
                                       HttpServletRequest httpRequest,
                                       RedirectAttributes redirectAttributes) {
        try {
            ResultadoResponse resultado = sessaoQuizApplicationService.submeter(request, httpRequest);
            if (!isUsuarioLogado(httpRequest)) {
                redirectAttributes.addFlashAttribute("modoVisitante", true);
            }
            redirectAttributes.addFlashAttribute("resultado", resultado);
            return "redirect:/quizzes/" + resultado.quizId() + "/resultado";
        } catch (BusinessRuleException | ResourceNotFoundException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
            return "redirect:/sala/" + codigo;
        } catch (ForbiddenOperationException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
            return "redirect:/sessaoQuiz";
        }
    }

    // Jogar um quiz público de forma individual/assíncrona (aberto para visitantes e usuários logados)
    @GetMapping("/quizzes/{id}/jogar")
    @Transactional(readOnly = true)
    public String carregarQuizPublico(@PathVariable("id") Long id,
                                      HttpServletRequest httpRequest,
                                      Model model,
                                      RedirectAttributes redirectAttributes) {
        Quiz quiz = quizRepository.findById(id).orElse(null);
        if (quiz == null) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Quiz não encontrado.");
            return "redirect:/quizzes";
        }

        // Quiz privado: só entra com PIN
        if (quiz.getPrivacidade() != Privacidade.PUBLICO) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Este quiz é privado. Informe o código PIN para jogar.");
            return "redirect:/quizzes/" + id + "/pin";
        }

        // Antifraude de tempo (3.2): o servidor guarda quando a partida foi servida
        tentativaQuizApplicationService.registrarInicioPartida(id, httpRequest);

        // Obs.: não sobrescrever "usuarioLogado" aqui; a navbar espera o UsuarioResponse do GlobalModelAttributes
        model.addAttribute("quiz", QuizJogoResponse.from(quiz));
        return "sessao/jogar";
    }

    // Submeter respostas do jogo individual:
    // - Logado: salva no banco e entra no ranking.
    // - Visitante: guarda TentativaPendente apenas na HttpSession (vinculada se fizer login depois).
    @PostMapping("/quizzes/{id}/submeter")
    public String submeterQuizPublico(@PathVariable("id") Long id,
                                      @ModelAttribute SubmissaoQuizForm form,
                                      HttpServletRequest httpRequest,
                                      RedirectAttributes redirectAttributes) {
        try {
            FinalizarTentativaRequest request = converterParaRequest(id, form, httpRequest);
            ResultadoResponse resultado = tentativaQuizApplicationService.finalizarIndividual(request, httpRequest);

            if (!isUsuarioLogado(httpRequest)) {
                redirectAttributes.addFlashAttribute("modoVisitante", true);
            }

            redirectAttributes.addFlashAttribute("resultado", resultado);
            return "redirect:/quizzes/" + id + "/resultado";
        } catch (BusinessRuleException | ResourceNotFoundException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
            return "redirect:/quizzes/" + id + "/jogar";
        } catch (ForbiddenOperationException e) {
            redirectAttributes.addFlashAttribute("mensagemErro", e.getMessage());
            return "redirect:/quizzes/" + id + "/pin";
        }
    }

    // Exibição de pontuação e resultado
    @GetMapping("/quizzes/{id}/resultado")
    public String exibirResultado(@PathVariable("id") Long id,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {
        // O resultado chega por flash attribute (vale para um único redirect).
        if (!model.containsAttribute("resultado")) {
            redirectAttributes.addFlashAttribute("mensagemErro", "Nenhum resultado para exibir. Jogue o quiz para ver sua pontuação.");
            return "redirect:/quizzes";
        }
        model.addAttribute("quizId", id);
        return "sessao/resultado";
    }

    // ---------------- Helpers e Form DTO ----------------

    private FinalizarTentativaRequest converterParaRequest(Long pathQuizId,
                                                           SubmissaoQuizForm form,
                                                           HttpServletRequest httpRequest) {
        if (form != null && form.getQuizId() != null && !form.getQuizId().equals(pathQuizId)) {
            throw new BusinessRuleException("O quiz informado no formulário não confere com o quiz da partida.");
        }

        int tempoTotal = (form != null && form.getTempoTotalGasto() != null && form.getTempoTotalGasto() >= 0)
                ? form.getTempoTotalGasto()
                : 0;

        List<RespostaRequest> respostas = new ArrayList<>();

        if (form != null && form.getRespostas() != null) {
            for (RespostaForm r : form.getRespostas()) {
                // alternativaId ausente = tempo esgotado/sem resposta (conta com 0 ponto)
                if (r != null && r.getPerguntaId() != null) {
                    respostas.add(new RespostaRequest(r.getPerguntaId(), r.getAlternativaId(), r.getTempoMs()));
                }
            }
        }

        // Fallback caso o HTML envie inputs no formato resposta_{perguntaId}={alternativaId}
        if (respostas.isEmpty()) {
            for (Map.Entry<String, String[]> entry : httpRequest.getParameterMap().entrySet()) {
                String key = entry.getKey();
                if ((key.startsWith("resposta_") || key.startsWith("pergunta_")) && entry.getValue().length > 0) {
                    try {
                        Long perguntaId = Long.parseLong(key.substring(key.indexOf('_') + 1));
                        Long alternativaId = Long.parseLong(entry.getValue()[0]);
                        respostas.add(new RespostaRequest(perguntaId, alternativaId));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        return new FinalizarTentativaRequest(pathQuizId, tempoTotal, respostas);
    }

    private boolean isUsuarioLogado(HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        return session != null
                && session.getAttribute(TentativaQuizApplicationService.ATTR_USUARIO_LOGADO) != null;
    }

    public static class SubmissaoQuizForm {
        private Long quizId;
        private Integer tempoTotalGasto;
        private List<RespostaForm> respostas = new ArrayList<>();

        public Long getQuizId() { return quizId; }
        public void setQuizId(Long quizId) { this.quizId = quizId; }

        public Integer getTempoTotalGasto() { return tempoTotalGasto; }
        public void setTempoTotalGasto(Integer tempoTotalGasto) { this.tempoTotalGasto = tempoTotalGasto; }

        public List<RespostaForm> getRespostas() { return respostas; }
        public void setRespostas(List<RespostaForm> respostas) { this.respostas = respostas; }
    }

    public static class RespostaForm {
        private Long perguntaId;
        private Long alternativaId;
        private Long tempoMs;

        public Long getTempoMs() { return tempoMs; }
        public void setTempoMs(Long tempoMs) { this.tempoMs = tempoMs; }

        public Long getPerguntaId() { return perguntaId; }
        public void setPerguntaId(Long perguntaId) { this.perguntaId = perguntaId; }

        public Long getAlternativaId() { return alternativaId; }
        public void setAlternativaId(Long alternativaId) { this.alternativaId = alternativaId; }
    }
}