package com.juino.estoque.auth;

import com.juino.estoque.config.Database;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class AuthRepository {
    private final Database database;

    public AuthRepository(Database database) { this.database = database; }

    public record Credenciais(Usuario usuario, String hash) {}

    public Credenciais porEmail(String email) throws SQLException {
        String sql = "SELECT id, nome, email, papel, grupo_id, senha_hash FROM usuarios WHERE email = ?";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                return new Credenciais(ler(rows), rows.getString("senha_hash"));
            }
        }
    }

    public List<Usuario> listar() throws SQLException {
        List<Usuario> usuarios = new ArrayList<>();
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(
                 "SELECT id, nome, email, papel, grupo_id FROM usuarios ORDER BY id");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) usuarios.add(ler(rows));
        }
        return usuarios;
    }

    public Usuario criar(UsuarioForm form, String hash) throws SQLException {
        String sql = "INSERT INTO usuarios (nome, email, senha_hash, papel, grupo_id) VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, form.nome().trim());
            statement.setString(2, form.email().trim().toLowerCase());
            statement.setString(3, hash);
            statement.setString(4, form.papel());
            statement.setLong(5, form.grupoId());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return new Usuario(keys.getLong(1), form.nome().trim(), form.email().trim().toLowerCase(), form.papel(), form.grupoId());
            }
        }
    }

    public boolean temUsuarios() throws SQLException {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM usuarios");
             ResultSet rows = statement.executeQuery()) {
            rows.next();
            return rows.getLong(1) > 0;
        }
    }

    private Usuario ler(ResultSet rows) throws SQLException {
        return new Usuario(rows.getLong("id"), rows.getString("nome"),
            rows.getString("email"), rows.getString("papel"), rows.getLong("grupo_id"));
    }
}
