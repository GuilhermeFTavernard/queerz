// demo/src/main/java/br/edu/ufersa/queerz/demo/quiz/QuizController.java
package br.edu.ufersa.queerz.demo.quiz;

import br.edu.ufersa.queerz.demo.quiz.dto.QuizDetalheResponse;
import br.edu.ufersa.queerz.demo.quiz.dto.QuizRequest;
import br.edu.ufersa.queerz.demo.quiz.dto.QuizResponse;
import br.edu.ufersa.queerz.demo.sessaoQuiz.SessaoQuizApplicationService;
import br.edu.ufersa.queerz.demo.sessaoQuiz.dto.SessaoResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class QuizController {

    private final QuizApplicationService quizApplicationService;
    private final SessaoQuizApplicationService sessaoQuizApplicationService;

    public QuizController(
            QuizApplicationService quizApplicationService,
            SessaoQuizApplicationService sessaoQuizApplicationService) {
        this.quizApplicationService = quizApplicationService;
        this.sessaoQuizApplicationService = sessaoQuizApplicationService;
    }

    @GetMapping("/quizzes")
    public String listarQuizzes(@RequestParam(required = false) String busca, Model model) {
        List<QuizResponse> quizzes = quizApplicationService.listarTodos(busca);
        model.addAttribute("quizzes", quizzes);
        model.addAttribute("busca", busca);
        return "quizzes/publicos";
    }

    @GetMapping("/meus-quizzes")
    public String listarMeusQuizzes(
            @RequestParam(required = false) String busca,
            HttpServletRequest httpRequest,
            Model model) {
        HttpSession session = httpRequest.getSession(false);
        if (session == null || session.getAttribute(QuizApplicationService.ATTR_USUARIO_LOGADO) == null) {
            return "redirect:/login";
        }
        List<QuizResponse> quizzes = quizApplicationService.listarMeus(busca, httpRequest);
        model.addAttribute("quizzes", quizzes);
        model.addAttribute("busca", busca);
        return "quizzes/meus-quizzes";
    }

    @GetMapping("/quizzes/novo")
    public String formularioNovoQuiz(Model model) {
        System.out.println("Chegou");
        if (!model.containsAttribute("quizRequest")) {
            System.out.println("Chegou");
            model.addAttribute("quizRequest", new QuizRequest("", "", Privacidade.PUBLICO));
        }
        return "quizzes/form-quiz";
    }

    @PostMapping("/quizzes")
    public String criarQuiz(
            @Valid @ModelAttribute("quizRequest") QuizRequest quizRequest,
            BindingResult bindingResult,
            HttpServletRequest httpRequest,
            RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            return "quizzes/form-quiz";
        }

        quizApplicationService.criar(quizRequest, httpRequest);
        redirectAttributes.addFlashAttribute("mensagemSucesso", "Quiz criado com sucesso!");
        return "redirect:/meus-quizzes";
    }

    @GetMapping({"/quizzes/{id}"})
    public String formularioEditarQuiz(@PathVariable Long id, HttpServletRequest httpRequest, Model model) {
        QuizDetalheResponse quiz = quizApplicationService.buscarPorIdComPerguntas(id, httpRequest);
        model.addAttribute("quiz", quiz);
        if (!model.containsAttribute("quizRequest")) {
            model.addAttribute("quizRequest", new QuizRequest(quiz.titulo(), quiz.descricao(), quiz.privacidade()));
        }
        return "quizzes/form-quiz";
    }

    @PostMapping("/quizzes/{id}")
    public String editarQuiz(
            @PathVariable Long id,
            @Valid @ModelAttribute("quizRequest") QuizRequest quizRequest,
            BindingResult bindingResult,
            HttpServletRequest httpRequest,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (bindingResult.hasErrors()) {
            model.addAttribute("quiz", quizApplicationService.buscarPorIdComPerguntas(id, httpRequest));
            return "quizzes/form-quiz";
        }

        quizApplicationService.atualizar(id, quizRequest, httpRequest);
        redirectAttributes.addFlashAttribute("mensagemSucesso", "Quiz atualizado com sucesso!");
        return "redirect:/meus-quizzes";
    }

    @DeleteMapping("/quizzes/{id}")
    public String excluirQuiz(
            @PathVariable Long id,
            HttpServletRequest httpRequest,
            RedirectAttributes redirectAttributes) {
        quizApplicationService.remover(id, httpRequest);
        redirectAttributes.addFlashAttribute("mensagemSucesso", "Quiz excluído com sucesso.");
        return "redirect:/meus-quizzes";
    }

    @PostMapping("/quizzes/{id}/sessao")
    public String abrirSessao(
            @PathVariable Long id,
            HttpServletRequest httpRequest,
            RedirectAttributes redirectAttributes) {
        SessaoResponse sessao = sessaoQuizApplicationService.abrir(id, httpRequest);
        redirectAttributes.addFlashAttribute("mensagemSucesso", "Sala aberta! Código PIN: " + sessao.codigo());
        return "redirect:/meus-quizzes";
    }

    @PostMapping("/sessao/{codigo}/encerrar")
    public String encerrarSessao(
            @PathVariable String codigo,
            HttpServletRequest httpRequest,
            RedirectAttributes redirectAttributes) {
        sessaoQuizApplicationService.encerrar(codigo, httpRequest);
        redirectAttributes.addFlashAttribute("mensagemSucesso", "Sala encerrada com sucesso.");
        return "redirect:/meus-quizzes";
    }
}