// demo/src/main/java/br/edu/ufersa/queerz/demo/autenticar/controller/AuthController.java
package br.edu.ufersa.queerz.demo.autenticar;

import br.edu.ufersa.queerz.demo.autenticar.dto.LoginRequest;
import br.edu.ufersa.queerz.demo.usuario.dto.UsuarioRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Login/cadastro. O parâmetro {@code retorno} (caminho interno, validado contra open-redirect)
 * é repassado entre /login e /cadastro e vira o destino após o login. Contrato com os templates:
 * model attribute {@code retorno} (String; "" quando ausente/inválido) para o campo hidden
 * {@code name="retorno"} de login.html e cadastro.html.
 *
 * Nenhuma das rotas invalida a sessão HTTP: o login precisa ocorrer na mesma sessão em que o
 * convidado jogou para o vínculo de TENTATIVAS_PENDENTES funcionar.
 */
@Controller
public class AuthController {

    private final AuthApplicationService authApplicationService;
    private final AuthDomainService authDomainService;

    public AuthController(AuthApplicationService authApplicationService,
                          AuthDomainService authDomainService) {
        this.authApplicationService = authApplicationService;
        this.authDomainService = authDomainService;
    }

    @GetMapping("/login")
    public String exibirLogin(@RequestParam(value = "retorno", required = false) String retorno,
                              Model model, HttpSession session) {
        if (session.getAttribute("USUARIO_LOGADO") != null) {
            return "redirect:" + authDomainService.resolverRetorno(retorno);
        }
        if (!model.containsAttribute("loginRequest")) {
            model.addAttribute("loginRequest", new LoginRequest("", ""));
        }
        model.addAttribute("retorno", retornoParaFormulario(retorno));
        return "login";
    }

    @PostMapping("/login")
    public String realizarLogin(
            @Valid @ModelAttribute("loginRequest") LoginRequest loginRequest,
            BindingResult bindingResult,
            @RequestParam(value = "retorno", required = false) String retorno,
            HttpSession session,
            Model model) {

        model.addAttribute("retorno", retornoParaFormulario(retorno));

        if (bindingResult.hasErrors()) {
            return "login";
        }

        try {
            authApplicationService.login(loginRequest, session);
            return "redirect:" + authDomainService.resolverRetorno(retorno);
        } catch (RuntimeException ex) {
            model.addAttribute("erroLogin", ex.getMessage());
            return "login";
        }
    }

    @GetMapping("/cadastro")
    public String exibirCadastro(@RequestParam(value = "retorno", required = false) String retorno,
                                 Model model, HttpSession session) {
        if (session.getAttribute("USUARIO_LOGADO") != null) {
            return "redirect:" + authDomainService.resolverRetorno(retorno);
        }
        if (!model.containsAttribute("usuarioRequest")) {
            model.addAttribute("usuarioRequest", new UsuarioRequest("", "", ""));
        }
        model.addAttribute("retorno", retornoParaFormulario(retorno));
        return "cadastro";
    }

    @PostMapping("/cadastro")
    public String cadastrar(
            @Valid @ModelAttribute("usuarioRequest") UsuarioRequest usuarioRequest,
            BindingResult bindingResult,
            @RequestParam(value = "retorno", required = false) String retorno,
            Model model,
            RedirectAttributes redirectAttributes) {

        model.addAttribute("retorno", retornoParaFormulario(retorno));

        if (bindingResult.hasErrors()) {
            return "cadastro";
        }

        try {
            authApplicationService.cadastrar(usuarioRequest);
            redirectAttributes.addFlashAttribute("mensagemSucesso", "Conta criada com sucesso! Faça login para continuar.");
            if (authDomainService.retornoValido(retorno)) {
                redirectAttributes.addAttribute("retorno", retorno); // vira ?retorno=... (codificado) em /login
            }
            return "redirect:/login";
        } catch (RuntimeException ex) {
            bindingResult.rejectValue("email", "email.duplicado", ex.getMessage());
            return "cadastro";
        }
    }

    /** Valor do campo hidden: o retorno válido ou string vazia. */
    private String retornoParaFormulario(String retorno) {
        return authDomainService.retornoValido(retorno) ? retorno : "";
    }
}
