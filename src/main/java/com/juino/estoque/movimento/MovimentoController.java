package com.juino.estoque.movimento;

import com.juino.estoque.auth.GrupoContext;
import com.juino.estoque.config.Database;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/movimentacoes")
public class MovimentoController {
    private final Database database;
    public MovimentoController(Database database) { this.database = database; }

    @GetMapping
    public List<Movimento> listar(HttpSession session) throws SQLException {
        String sql = """
            SELECT id, produto_nome, tipo, origem, referencia, quantidade, criada_em
            FROM movimentacoes WHERE grupo_id = ? ORDER BY id DESC LIMIT 30
            """;
        List<Movimento> movimentos = new ArrayList<>();
        try (var connection = database.connect();
             var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, GrupoContext.atual(session));
            try (var rows = statement.executeQuery()) {
                while (rows.next()) movimentos.add(new Movimento(rows.getLong("id"),
                    rows.getString("produto_nome"), rows.getString("tipo"),
                    rows.getString("origem"), rows.getString("referencia"),
                    rows.getInt("quantidade"), rows.getTimestamp("criada_em").toLocalDateTime()));
            }
        }
        return movimentos;
    }
}
