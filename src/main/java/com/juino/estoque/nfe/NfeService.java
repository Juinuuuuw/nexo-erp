package com.juino.estoque.nfe;

import com.juino.estoque.config.Database;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@Service
public class NfeService {
    private final Database database;
    public NfeService(Database database) { this.database = database; }

    public record ItemPreview(int indice, String sku, String nome, BigDecimal quantidade,
        String unidadeNota, BigDecimal preco, Long produtoSugeridoId) {}
    public record Preview(String chave, String numero, String fornecedor, List<ItemPreview> itens) {}
    public record Opcao(int indice, Long produtoId, String unidadeVenda, BigDecimal fator) {}
    public record NotaImportada(long id, String chave, String numero, String fornecedor,
        int itens, int unidades, LocalDateTime importadaEm, List<String> produtos) {}
    private record Item(String sku, String nome, BigDecimal quantidade, String unidadeNota, BigDecimal preco) {}
    private record Nota(String chave, String numero, String fornecedor, List<Item> itens) {}

    public List<NotaImportada> listar(long grupoId) throws SQLException {
        String sql = """
            SELECT id, chave, numero, fornecedor, itens, unidades, importada_em
            FROM notas_fiscais
            WHERE grupo_id = ?
            ORDER BY id DESC
            """;
        List<NotaImportada> notas = new ArrayList<>();
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, grupoId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    String numero = rows.getString("numero");
                    notas.add(new NotaImportada(
                        rows.getLong("id"),
                        rows.getString("chave"),
                        numero,
                        rows.getString("fornecedor"),
                        rows.getInt("itens"),
                        rows.getInt("unidades"),
                        rows.getTimestamp("importada_em").toLocalDateTime(),
                        listarProdutosDaNota(connection, grupoId, numero)
                    ));
                }
            }
        }
        return notas;
    }

    private List<String> listarProdutosDaNota(Connection connection, long grupoId, String numero) throws SQLException {
        String sql = """
            SELECT produto_nome, quantidade
            FROM movimentacoes
            WHERE grupo_id = ? AND origem = 'NFE' AND referencia = ?
            ORDER BY id ASC
            """;
        List<String> produtos = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, grupoId);
            statement.setString(2, numero);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    produtos.add(rows.getString("produto_nome") + " (+" + rows.getInt("quantidade") + ")");
                }
            }
        }
        return produtos;
    }

    public Preview preview(MultipartFile arquivo, long grupoId) throws Exception {
        Nota nota = lerXml(arquivo);
        List<ItemPreview> itens = new ArrayList<>();
        try (Connection connection = database.connect()) {
            for (int i = 0; i < nota.itens().size(); i++) {
                Item item = nota.itens().get(i);
                Long match = buscarPorSku(connection, grupoId, item.sku());
                itens.add(new ItemPreview(i, item.sku(), item.nome(), item.quantidade(),
                    item.unidadeNota(), item.preco(), match));
            }
        }
        return new Preview(nota.chave(), nota.numero(), nota.fornecedor(), itens);
    }

    public NfeImportResult importar(MultipartFile arquivo, List<Opcao> opcoes, long grupoId) throws Exception {
        Nota nota = lerXml(arquivo);
        if (opcoes == null || opcoes.size() != nota.itens().size())
            throw new IllegalArgumentException("Revise todos os itens antes de confirmar a entrada.");
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                if (jaImportada(connection, grupoId, nota.chave()))
                    throw new IllegalArgumentException("Esta NF-e já foi importada neste grupo.");
                List<Long> ids = new ArrayList<>();
                int unidades = 0;
                List<Integer> quantidades = new ArrayList<>();
                for (int i = 0; i < nota.itens().size(); i++) {
                    Opcao opcao = opcoes.get(i);
                    Item item = nota.itens().get(i);
                    if (opcao == null || opcao.indice() != i || opcao.fator() == null ||
                        opcao.fator().signum() <= 0 || opcao.unidadeVenda() == null ||
                        opcao.unidadeVenda().isBlank() || opcao.unidadeVenda().length() > 12)
                        throw new IllegalArgumentException("Confira a unidade e a conversão do item " + (i + 1) + ".");
                    int qtd;
                    try { qtd = item.quantidade().multiply(opcao.fator()).intValueExact(); }
                    catch (ArithmeticException error) {
                        throw new IllegalArgumentException("A conversão do item " + (i + 1) + " precisa resultar em unidades inteiras.");
                    }
                    if (qtd <= 0 || qtd > 1_000_000)
                        throw new IllegalArgumentException("Quantidade convertida inválida no item " + (i + 1) + ".");
                    quantidades.add(qtd);
                    unidades = Math.addExact(unidades, qtd);
                }
                long notaId = inserirNota(connection, grupoId, nota, unidades);
                for (int i = 0; i < nota.itens().size(); i++) {
                    Item item = nota.itens().get(i);
                    Opcao opcao = opcoes.get(i);
                    int qtd = quantidades.get(i);
                    long produtoId = opcao.produtoId() == null
                        ? criarOuSomar(connection, grupoId, item, opcao.unidadeVenda(), opcao.fator(), qtd)
                        : somarExistente(connection, grupoId, opcao.produtoId(), opcao.unidadeVenda(), qtd);
                    ids.add(produtoId);
                    registrarEntrada(connection, grupoId, produtoId, item.nome(), nota.numero(), qtd);
                }
                connection.commit();
                return new NfeImportResult(notaId, nota.numero(), nota.fornecedor(), nota.itens().size(), unidades, ids);
            } catch (Exception error) {
                connection.rollback();
                throw error;
            }
        }
    }

    private Nota lerXml(MultipartFile arquivo) throws Exception {
        if (arquivo == null || arquivo.isEmpty()) throw new IllegalArgumentException("Selecione um XML de NF-e.");
        if (arquivo.getSize() > 2_000_000) throw new IllegalArgumentException("O XML deve ter no máximo 2 MB.");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            var document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(arquivo.getBytes()));
            Element inf = first(document.getDocumentElement(), "infNFe");
            if (inf == null) throw new IllegalArgumentException("XML sem estrutura de NF-e (infNFe).");
            String chave = inf.getAttribute("Id").trim();
            String numero = childText(first(inf, "ide"), "nNF");
            String fornecedor = childText(first(inf, "emit"), "xNome");
            if (chave.isBlank() || numero.isBlank() || fornecedor.isBlank() || chave.length() > 100 ||
                numero.length() > 30 || fornecedor.length() > 150)
                throw new IllegalArgumentException("A NF-e precisa ter chave, número e emitente válidos.");
            NodeList dets = inf.getElementsByTagNameNS("*", "det");
            if (dets.getLength() == 0) throw new IllegalArgumentException("A NF-e não contém produtos.");
            List<Item> itens = new ArrayList<>();
            for (int i = 0; i < dets.getLength(); i++) {
                Element prod = first((Element) dets.item(i), "prod");
                String sku = childText(prod, "cProd").toUpperCase();
                String nome = childText(prod, "xProd");
                String unidade = childText(prod, "uCom");
                if (unidade.isBlank()) unidade = "UN";
                if (sku.isBlank() || sku.length() > 40 || nome.isBlank() || nome.length() > 120)
                    throw new IllegalArgumentException("Um item da NF-e tem código ou descrição inválidos.");
                BigDecimal qtd = new BigDecimal(childText(prod, "qCom"));
                BigDecimal preco = new BigDecimal(childText(prod, "vUnCom"))
                    .setScale(2, RoundingMode.HALF_UP);
                if (qtd.signum() <= 0 || preco.signum() < 0 || preco.precision() > 12)
                    throw new IllegalArgumentException("Um item da NF-e tem quantidade ou preço inválido.");
                itens.add(new Item(sku, nome, qtd, unidade, preco));
            }
            return new Nota(chave, numero, fornecedor, itens);
        } catch (IllegalArgumentException error) { throw error; }
        catch (Exception error) { throw new IllegalArgumentException("Não foi possível ler este XML de NF-e."); }
    }

    private Element first(Element parent, String name) {
        if (parent == null) return null;
        NodeList nodes = parent.getElementsByTagNameNS("*", name);
        return nodes.getLength() > 0 ? (Element) nodes.item(0) : null;
    }
    private String childText(Element parent, String name) {
        Element child = first(parent, name);
        return child == null ? "" : child.getTextContent().trim();
    }

    private Long buscarPorSku(Connection connection, long grupoId, String sku) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT id FROM produtos WHERE grupo_id = ? AND sku = ?")) {
            statement.setLong(1, grupoId); statement.setString(2, sku);
            try (ResultSet rows = statement.executeQuery()) { return rows.next() ? rows.getLong(1) : null; }
        }
    }

    private boolean jaImportada(Connection connection, long grupoId, String chave) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT id FROM notas_fiscais WHERE grupo_id = ? AND chave = ?")) {
            statement.setLong(1, grupoId); statement.setString(2, chave);
            try (ResultSet rows = statement.executeQuery()) { return rows.next(); }
        }
    }

    private long inserirNota(Connection connection, long grupoId, Nota nota, int unidades) throws SQLException {
        String sql = "INSERT INTO notas_fiscais (chave, numero, fornecedor, itens, unidades, grupo_id) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, nota.chave()); statement.setString(2, nota.numero());
            statement.setString(3, nota.fornecedor()); statement.setInt(4, nota.itens().size());
            statement.setInt(5, unidades); statement.setLong(6, grupoId);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        }
    }

    private long criarOuSomar(Connection connection, long grupoId, Item item, String unidade,
        BigDecimal fator, int qtd) throws SQLException {
        Long id = buscarPorSku(connection, grupoId, item.sku());
        if (id != null) return somarExistente(connection, grupoId, id, unidade, qtd);
        String sql = "INSERT INTO produtos (nome, sku, categoria, preco, quantidade, minimo, unidade, grupo_id) VALUES (?, ?, 'Importado', ?, ?, 0, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, item.nome()); statement.setString(2, item.sku());
            statement.setBigDecimal(3, item.preco().divide(fator, 2, RoundingMode.HALF_UP)); statement.setInt(4, qtd);
            statement.setString(5, unidade.trim().toUpperCase()); statement.setLong(6, grupoId);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        }
    }

    private long somarExistente(Connection connection, long grupoId, long produtoId,
        String unidade, int qtd) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "UPDATE produtos SET quantidade = quantidade + ? WHERE id = ? AND grupo_id = ? AND unidade = ?")) {
            statement.setInt(1, qtd); statement.setLong(2, produtoId); statement.setLong(3, grupoId);
            statement.setString(4, unidade.trim().toUpperCase());
            if (statement.executeUpdate() == 0)
                throw new IllegalArgumentException("Produto associado não existe neste grupo ou usa outra unidade de venda.");
            return produtoId;
        }
    }

    private void registrarEntrada(Connection connection, long grupoId, long produtoId,
        String nome, String numero, int qtd) throws SQLException {
        String sql = "INSERT INTO movimentacoes (produto_id, produto_nome, tipo, origem, referencia, quantidade, grupo_id) VALUES (?, ?, 'ENTRADA', 'NFE', ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, produtoId); statement.setString(2, nome); statement.setString(3, numero);
            statement.setInt(4, qtd); statement.setLong(5, grupoId); statement.executeUpdate();
        }
    }
}
