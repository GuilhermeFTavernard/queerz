// demo/src/main/java/br/edu/ufersa/queerz/demo/autenticar/service/AuthApplicationService.java
package br.edu.ufersa.queerz.demo.autenticar;

import br.edu.ufersa.queerz.demo.autenticar.dto.LoginRequest;
import br.edu.ufersa.queerz.demo.tentativaQuiz.TentativaQuizApplicationService;
import br.edu.ufersa.queerz.demo.usuario.dto.UsuarioRequest;
import br.edu.ufersa.queerz.demo.usuario.dto.UsuarioResponse;
import br.edu.ufersa.queerz.demo.usuario.UserRole;
import br.edu.ufersa.queerz.demo.usuario.Usuario;
import br.edu.ufersa.queerz.demo.usuario.UsuarioRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuthApplicationService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final TentativaQuizApplicationService tentativaQuizApplicationService;

    public AuthApplicationService(UsuarioRepository usuarioRepository,
                                  PasswordEncoder passwordEncoder,
                                  TentativaQuizApplicationService tentativaQuizApplicationService) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.tentativaQuizApplicationService = tentativaQuizApplicationService;
    }

    // Não pode ser readOnly: o vínculo de tentativas pendentes faz UPDATE na mesma transação.
    @Transactional
    public void login(LoginRequest request, HttpSession session) {
        Usuario usuario = usuarioRepository.findByEmail(request.email())
                .orElseThrow(() -> new IllegalArgumentException("E-mail ou senha inválidos."));

        if (!passwordEncoder.matches(request.senha(), usuario.getSenha())) {
            throw new IllegalArgumentException("E-mail ou senha inválidos.");
        }

        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                usuario.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getRole().name()))
        );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);

        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        session.setAttribute("USUARIO_LOGADO_ID", usuario.getId());
        session.setAttribute("USUARIO_LOGADO", UsuarioResponse.from(usuario));

        // Convidado que jogou antes de entrar: vincula as tentativas desta sessão HTTP (ids da sessão, nunca de parâmetro)
        tentativaQuizApplicationService.vincularPendentes(session, usuario.getId());
    }

    @Transactional
    public void cadastrar(UsuarioRequest request) {
        if (usuarioRepository.existsByEmail(request.email())) {
            throw new IllegalArgumentException("Já existe uma conta cadastrada com este e-mail.");
        }

        Usuario novo = new Usuario();
        novo.setNome(request.nome());
        novo.setEmail(request.email());
        novo.setSenha(passwordEncoder.encode(request.senha()));
        novo.setRole(UserRole.USER);

        usuarioRepository.save(novo);
    }
}