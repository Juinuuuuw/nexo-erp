package com.juino.estoque.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService service;
    private final GrupoRepository groups;
    public AuthController(AuthService service, GrupoRepository groups) { this.service = service; this.groups = groups; }

    @PostMapping("/login")
    public Usuario login(@RequestBody LoginForm form, HttpServletRequest request) throws SQLException {
        Usuario user = service.login(form);
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        request.getSession(true).setAttribute("usuario", user);
        request.getSession().setAttribute("grupoAtivo", user.grupoId());
        return user;
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    @GetMapping("/me")
    public Usuario me(HttpSession session) {
        return (Usuario) session.getAttribute("usuario");
    }

    @GetMapping("/usuarios")
    public List<Usuario> usuarios(HttpSession session) throws SQLException {
        return service.listar((Usuario) session.getAttribute("usuario"));
    }

    @PostMapping("/usuarios")
    @ResponseStatus(HttpStatus.CREATED)
    public Usuario criar(@RequestBody UsuarioForm form, HttpSession session) throws SQLException {
        return service.criar((Usuario) session.getAttribute("usuario"), form);
    }

    public record NomeGrupo(String nome) {}
    public record GrupoSelecionado(long grupoId) {}

    @GetMapping("/grupos")
    public List<Grupo> grupos(HttpSession session) throws SQLException {
        return service.grupos((Usuario) session.getAttribute("usuario"));
    }

    @PostMapping("/grupos")
    @ResponseStatus(HttpStatus.CREATED)
    public Grupo criarGrupo(@RequestBody NomeGrupo form, HttpSession session) throws SQLException {
        return service.criarGrupo((Usuario) session.getAttribute("usuario"), form.nome());
    }

    @PostMapping("/grupo-ativo")
    public Grupo selecionar(@RequestBody GrupoSelecionado form, HttpSession session) throws SQLException {
        Grupo grupo = service.selecionarGrupo((Usuario) session.getAttribute("usuario"), form.grupoId());
        session.setAttribute("grupoAtivo", grupo.id());
        return grupo;
    }

    @GetMapping("/grupo-atual")
    public Grupo grupoAtual(HttpSession session) throws SQLException {
        return groups.buscar(GrupoContext.atual(session));
    }
}
