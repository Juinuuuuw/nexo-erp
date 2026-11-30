package com.juino.estoque.venda;

import com.juino.estoque.config.Database;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class VendaService {
    private final Database database;
    public VendaService(Database database) { this.database = database; }

    private record Linha(long id, String nome, int quantidade, BigDecimal preco) {}

    public VendaResult vender(VendaForm form, long grupoId) throws SQLException {
        if (form == null || (!"DINHEIRO".equals(form.pagamento()) &&
            !"PIX".equals(form.pagamento()) && !"CARTAO".equals(form.pagamento())))
            throw new IllegalArgumentException("Selecione uma forma de pagamento válida.");
        if (form.itens() == null || form.itens().isEmpty())
            throw new IllegalArgumentException("Adicione pelo menos um produto à venda.");
        Map<Long, Integer> requested = new LinkedHashMap<>();
        for (VendaItemForm item : form.itens()) {
            if (item == null || item.produtoId() == null || item.quantidade() == null || item.quantidade() <= 0)
                throw new IllegalArgumentException("Informe produtos e quantidades válidas.");
            requested.merge(item.produtoId(), item.quantidade(), Math::addExact);
        }

        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                Map<Long, Linha> linhas = new LinkedHashMap<>();
                BigDecimal total = BigDecimal.ZERO;
                int unidades = 0;
                for (var entry : requested.entrySet()) {
                    Linha linha = buscarProduto(connection, grupoId, entry.getKey(), entry.getValue());
                    baixarEstoque(connection, grupoId, linha);
                    linhas.put(entry.getKey(), linha);
                    total = total.add(linha.preco().multiply(BigDecimal.valueOf(linha.quantidade())));
                    unidades += linha.quantidade();
                }
                BigDecimal desconto = form.desconto() == null ? BigDecimal.ZERO : form.desconto();
                if (desconto.signum() < 0 || desconto.scale() > 2 || desconto.compareTo(total) > 0)
                    throw new IllegalArgumentException("O desconto deve estar entre zero e o subtotal.");
                BigDecimal finalTotal = total.subtract(desconto);
                BigDecimal recebido = form.recebido();
                if ("DINHEIRO".equals(form.pagamento()) && (recebido == null || recebido.compareTo(finalTotal) < 0))
                    throw new IllegalArgumentException("O valor recebido deve cobrir o total da venda.");
                BigDecimal troco = "DINHEIRO".equals(form.pagamento()) ? recebido.subtract(finalTotal) : BigDecimal.ZERO;
                long vendaId = criarVenda(connection, grupoId, finalTotal, desconto, form.pagamento(), recebido);
                for (Linha linha : linhas.values()) {
                    criarItem(connection, vendaId, linha);
                    registrarSaida(connection, grupoId, vendaId, linha);
                }
                connection.commit();
                return new VendaResult(vendaId, unidades, total, desconto, finalTotal, form.pagamento(), troco);
            } catch (Exception error) {
                connection.rollback();
                throw error;
            }
        }
    }

    private Linha buscarProduto(Connection connection, long grupoId, long id, int quantity) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT nome, preco FROM produtos WHERE id = ? AND grupo_id = ?")) {
            statement.setLong(1, id);
            statement.setLong(2, grupoId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Um produto da venda não foi encontrado.");
                return new Linha(id, rows.getString("nome"), quantity, rows.getBigDecimal("preco"));
            }
        }
    }

    private void baixarEstoque(Connection connection, long grupoId, Linha linha) throws SQLException {
        String sql = "UPDATE produtos SET quantidade = quantidade - ? WHERE id = ? AND grupo_id = ? AND quantidade >= ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, linha.quantidade());
            statement.setLong(2, linha.id());
            statement.setLong(3, grupoId);
            statement.setInt(4, linha.quantidade());
            if (statement.executeUpdate() == 0)
                throw new IllegalArgumentException("Estoque insuficiente para " + linha.nome() + ".");
        }
    }

    private long criarVenda(Connection connection, long grupoId, BigDecimal total,
        BigDecimal desconto, String pagamento, BigDecimal recebido) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO vendas (canal, total, desconto, pagamento, recebido, grupo_id) VALUES ('PDV', ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            statement.setBigDecimal(1, total);
            statement.setBigDecimal(2, desconto);
            statement.setString(3, pagamento);
            statement.setBigDecimal(4, recebido);
            statement.setLong(5, grupoId);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        }
    }

    private void criarItem(Connection connection, long vendaId, Linha linha) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO venda_itens (venda_id, produto_id, quantidade, preco_unitario) VALUES (?, ?, ?, ?)")) {
            statement.setLong(1, vendaId);
            statement.setLong(2, linha.id());
            statement.setInt(3, linha.quantidade());
            statement.setBigDecimal(4, linha.preco());
            statement.executeUpdate();
        }
    }

    private void registrarSaida(Connection connection, long grupoId, long vendaId, Linha linha) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO movimentacoes (produto_id, produto_nome, tipo, origem, referencia, quantidade, grupo_id) VALUES (?, ?, 'SAIDA', 'PDV', ?, ?, ?)")) {
            statement.setLong(1, linha.id());
            statement.setString(2, linha.nome());
            statement.setString(3, String.valueOf(vendaId));
            statement.setInt(4, linha.quantidade());
            statement.setLong(5, grupoId);
            statement.executeUpdate();
        }
    }
}
