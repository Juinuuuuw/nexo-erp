package com.juino.estoque.produto;

import com.juino.estoque.config.Database;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class ProdutoRepository {
    private final Database database;

    public ProdutoRepository(Database database) {
        this.database = database;
    }

    public List<Produto> listar(long grupoId, String busca) throws SQLException {
        String sql = """
            SELECT id, nome, sku, categoria, preco, quantidade, minimo, unidade, criado_em
            FROM produtos
            WHERE grupo_id = ? AND (LOWER(nome) LIKE ? OR LOWER(sku) LIKE ? OR LOWER(categoria) LIKE ?)
            ORDER BY id DESC
            """;
        String filtro = "%" + busca.toLowerCase() + "%";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, grupoId);
            for (int i = 2; i <= 4; i++) statement.setString(i, filtro);
            try (ResultSet rows = statement.executeQuery()) {
                return lerLista(rows);
            }
        }
    }

    public Optional<Produto> buscarPorId(long grupoId, long id) throws SQLException {
        String sql = """
            SELECT id, nome, sku, categoria, preco, quantidade, minimo, unidade, criado_em
            FROM produtos WHERE id = ? AND grupo_id = ?
            """;
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            statement.setLong(2, grupoId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(lerProduto(rows)) : Optional.empty();
            }
        }
    }

    public Produto criar(long grupoId, ProdutoForm form) throws SQLException {
        String sql = """
            INSERT INTO produtos (nome, sku, categoria, preco, quantidade, minimo, unidade, grupo_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            preencher(statement, form);
            statement.setLong(8, grupoId);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("ID do produto não foi gerado.");
                return buscarPorId(grupoId, keys.getLong(1)).orElseThrow();
            }
        }
    }

    public boolean atualizar(long grupoId, long id, ProdutoForm form) throws SQLException {
        String sql = """
            UPDATE produtos SET nome = ?, sku = ?, categoria = ?, preco = ?,
                                quantidade = ?, minimo = ?, unidade = ?
            WHERE id = ? AND grupo_id = ?
            """;
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            preencher(statement, form);
            statement.setLong(8, id);
            statement.setLong(9, grupoId);
            return statement.executeUpdate() > 0;
        }
    }

    public boolean excluir(long grupoId, long id) throws SQLException {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM produtos WHERE id = ? AND grupo_id = ?")) {
            statement.setLong(1, id);
            statement.setLong(2, grupoId);
            return statement.executeUpdate() > 0;
        }
    }

    // Consulta escolhida para a tela de consultas: estoque menor ou igual ao limite informado.
    public List<Produto> consultarEstoqueBaixo(long grupoId, int limite) throws SQLException {
        String sql = """
            SELECT id, nome, sku, categoria, preco, quantidade, minimo, unidade, criado_em
            FROM produtos
            WHERE grupo_id = ? AND quantidade <= ?
            ORDER BY quantidade ASC, nome ASC
            """;
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, grupoId);
            statement.setInt(2, limite);
            try (ResultSet rows = statement.executeQuery()) {
                return lerLista(rows);
            }
        }
    }

    public Resumo resumo(long grupoId) throws SQLException {
        String sql = """
            SELECT COUNT(*) AS total_produtos,
                   COALESCE(SUM(quantidade), 0) AS unidades,
                   COALESCE(SUM(CASE WHEN quantidade <= minimo THEN 1 ELSE 0 END), 0) AS abaixo_minimo,
                   COALESCE(SUM(preco * quantidade), 0) AS valor_total
            FROM produtos WHERE grupo_id = ?
            """;
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, grupoId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return new Resumo(rows.getLong("total_produtos"), rows.getLong("unidades"),
                    rows.getLong("abaixo_minimo"), rows.getBigDecimal("valor_total"));
            }
        }
    }

    private void preencher(PreparedStatement statement, ProdutoForm form) throws SQLException {
        statement.setString(1, form.nome().trim());
        statement.setString(2, form.sku().trim().toUpperCase());
        statement.setString(3, form.categoria().trim());
        statement.setBigDecimal(4, form.preco());
        statement.setInt(5, form.quantidade());
        statement.setInt(6, form.minimo());
        statement.setString(7, form.unidade().trim().toUpperCase());
    }

    private List<Produto> lerLista(ResultSet rows) throws SQLException {
        List<Produto> produtos = new ArrayList<>();
        while (rows.next()) produtos.add(lerProduto(rows));
        return produtos;
    }

    private Produto lerProduto(ResultSet rows) throws SQLException {
        return new Produto(rows.getLong("id"), rows.getString("nome"), rows.getString("sku"),
                           rows.getString("categoria"), rows.getBigDecimal("preco"),
                           rows.getInt("quantidade"), rows.getInt("minimo"), rows.getString("unidade"),
                           rows.getTimestamp("criado_em").toLocalDateTime());
    }
}
