package com.juino.estoque.auth;

import java.sql.SQLException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

@Service
@Order(1)
public class AuthService implements CommandLineRunner {
    private final AuthRepository repository;
    private final PasswordCodec codec;
    private final GrupoRepository groups;
    private final String adminEmail;
    private final String adminPassword;

    public AuthService(AuthRepository repository, PasswordCodec codec, GrupoRepository groups,
        @Value("${app.admin.email}") String adminEmail,
        @Value("${app.admin.password}") String adminPassword) {
        this.repository = repository;
        this.codec = codec;
        this.groups = groups;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) throws SQLException {
        if (!repository.temUsuarios()) {
            repository.criar(new UsuarioForm("Administrador", adminEmail, adminPassword, "ADMIN", 1L),
                codec.hash(adminPassword));
        }
    }

    public Usuario login(LoginForm form) throws SQLException {
        if (form == null || form.email() == null || form.senha() == null)
            throw new AuthException("Informe e-mail e senha.", 400);
        AuthRepository.Credenciais found = repository.porEmail(form.email().trim().toLowerCase());
        if (found == null || !codec.matches(form.senha(), found.hash()))
            throw new AuthException("E-mail ou senha incorretos.", 401);
        return found.usuario();
    }

    public List<Usuario> listar(Usuario atual) throws SQLException {
        exigirAdmin(atual);
        return repository.listar();
    }

    public Usuario criar(Usuario atual, UsuarioForm form) throws SQLException {
        exigirAdmin(atual);
        if (form == null || form.nome() == null || form.nome().isBlank() || form.nome().length() > 100)
            throw new IllegalArgumentException("Informe um nome de até 100 caracteres.");
        if (form.email() == null || !form.email().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || form.email().length() > 150)
            throw new IllegalArgumentException("Informe um e-mail válido.");
        if (form.senha() == null || form.senha().length() < 8)
            throw new IllegalArgumentException("A senha deve ter pelo menos 8 caracteres.");
        if (!"ADMIN".equals(form.papel()) && !"OPERADOR".equals(form.papel()))
            throw new IllegalArgumentException("Escolha um papel válido.");
        if (form.grupoId() == null || !grupoExiste(form.grupoId()))
            throw new IllegalArgumentException("Escolha um grupo válido.");
        return repository.criar(form, codec.hash(form.senha()));
    }

    private boolean grupoExiste(long id) throws SQLException {
        return groups.existe(id);
    }

    public List<Grupo> grupos(Usuario atual) throws SQLException {
        if ("ADMIN".equals(atual.papel())) return groups.listar();
        return List.of(groups.buscar(atual.grupoId()));
    }

    public Grupo criarGrupo(Usuario atual, String nome) throws SQLException {
        exigirAdmin(atual);
        if (nome == null || nome.isBlank() || nome.trim().length() > 100)
            throw new IllegalArgumentException("Informe um nome de grupo de até 100 caracteres.");
        return groups.criar(nome);
    }

    public Grupo selecionarGrupo(Usuario atual, long id) throws SQLException {
        exigirAdmin(atual);
        Grupo grupo = groups.buscar(id);
        if (grupo == null) throw new IllegalArgumentException("Grupo não encontrado.");
        return grupo;
    }

    private void exigirAdmin(Usuario user) {
        if (user == null || !"ADMIN".equals(user.papel()))
            throw new AuthException("Apenas administradores podem gerenciar usuários.", 403);
    }
}
