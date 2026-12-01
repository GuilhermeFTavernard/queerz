package br.edu.ufersa.queerz.demo.autenticar;

import br.edu.ufersa.queerz.demo.shared.exception.InvalidCredentialsException;
import br.edu.ufersa.queerz.demo.usuario.Usuario;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Regra de autenticação: confere se o usuário existe e se a senha bate, sem revelar qual falhou. */
@Service
public class AuthDomainService {

    private final PasswordEncoder passwordEncoder;

    public AuthDomainService(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    public static final String RETORNO_PADRAO = "/home";
    private static final int RETORNO_MAX = 512;

    /**
     * Anti open-redirect: só caminhos internos (começam com "/", nunca "//", sem "://", sem "\\",
     * sem espaços/controle e sem "{ }", que o RedirectView trataria como variável de URI).
     */
    public boolean retornoValido(String retorno) {
        if (retorno == null || retorno.isEmpty() || retorno.length() > RETORNO_MAX) {
            return false;
        }
        if (!retorno.startsWith("/") || retorno.startsWith("//") || retorno.contains("://")) {
            return false;
        }
        return retorno.matches("^/[A-Za-z0-9_\\-./?=&%~+,:;@!*#]*$");
    }

    /** Destino pós-login: o {@code retorno} se for válido; senão /home. */
    public String resolverRetorno(String retorno) {
        return retornoValido(retorno) ? retorno : RETORNO_PADRAO;
    }

    public void validarCredenciais(Usuario usuario, String senhaPura) {
        // Mesma mensagem para "usuário nulo" e "senha errada" evita enumeração de usuários
        if (usuario == null || !passwordEncoder.matches(senhaPura, usuario.getPassword())) {
            throw new InvalidCredentialsException("E-mail ou senha inválidos");
        }
    }
}