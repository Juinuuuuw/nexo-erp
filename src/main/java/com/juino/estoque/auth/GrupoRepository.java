package com.juino.estoque.auth;

import com.juino.estoque.config.Database;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class GrupoRepository {
    private final Database database;
    public GrupoRepository(Database database) { this.database = database; }

    public List<Grupo> listar() throws SQLException {
        List<Grupo> groups = new ArrayList<>();
        try (var connection = database.connect();
             var statement = connection.prepareStatement("SELECT id, nome FROM grupos ORDER BY id");
             var rows = statement.executeQuery()) {
            while (rows.next()) groups.add(new Grupo(rows.getLong(1), rows.getString(2)));
        }
        return groups;
    }

    public Grupo buscar(long id) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement("SELECT id, nome FROM grupos WHERE id = ?")) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? new Grupo(rows.getLong(1), rows.getString(2)) : null;
            }
        }
    }

    public boolean existe(long id) throws SQLException { return buscar(id) != null; }

    public Grupo criar(String nome) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement(
                 "INSERT INTO grupos (nome) VALUES (?)", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, nome.trim());
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) { keys.next(); return new Grupo(keys.getLong(1), nome.trim()); }
        }
    }
}
