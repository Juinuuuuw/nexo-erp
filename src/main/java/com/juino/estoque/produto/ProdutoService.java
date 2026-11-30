package com.juino.estoque.produto;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ProdutoService {
    private final ProdutoRepository repository;

    public ProdutoService(ProdutoRepository repository) {
        this.repository = repository;
    }

    public List<Produto> listar(long grupoId, String busca) throws SQLException {
        return repository.listar(grupoId, busca == null ? "" : busca.trim());
    }

    public Produto buscar(long grupoId, long id) throws SQLException {
        return repository.buscarPorId(grupoId, id).orElseThrow(() -> new ProdutoNaoEncontradoException(id));
    }

    public Produto criar(long grupoId, ProdutoForm form) throws SQLException {
        validar(form);
        return repository.criar(grupoId, form);
    }

    public Produto atualizar(long grupoId, long id, ProdutoForm form) throws SQLException {
        validar(form);
        if (!repository.atualizar(grupoId, id, form)) throw new ProdutoNaoEncontradoException(id);
        return buscar(grupoId, id);
    }

    public void excluir(long grupoId, long id) throws SQLException {
        if (!repository.excluir(grupoId, id)) throw new ProdutoNaoEncontradoException(id);
    }

    public List<Produto> consultarEstoqueBaixo(long grupoId, int limite) throws SQLException {
        if (limite < 0) throw new IllegalArgumentException("O limite deve ser zero ou maior.");
        return repository.consultarEstoqueBaixo(grupoId, limite);
    }

    public Resumo resumo(long grupoId) throws SQLException {
        return repository.resumo(grupoId);
    }

    private void validar(ProdutoForm form) {
        if (form == null) throw new IllegalArgumentException("Informe os dados do produto.");
        if (vazio(form.nome()) || form.nome().trim().length() > 120)
            throw new IllegalArgumentException("O nome deve ter de 1 a 120 caracteres.");
        if (vazio(form.sku()) || form.sku().trim().length() > 40)
            throw new IllegalArgumentException("O SKU deve ter de 1 a 40 caracteres.");
        if (vazio(form.categoria()) || form.categoria().trim().length() > 80)
            throw new IllegalArgumentException("A categoria deve ter de 1 a 80 caracteres.");
        if (form.preco() == null || form.preco().compareTo(BigDecimal.ZERO) < 0
                || form.preco().scale() > 2 || form.preco().precision() > 12)
            throw new IllegalArgumentException("O preço deve ser positivo e ter até 2 casas decimais.");
        if (form.quantidade() == null || form.quantidade() < 0)
            throw new IllegalArgumentException("A quantidade deve ser zero ou maior.");
        if (form.minimo() == null || form.minimo() < 0)
            throw new IllegalArgumentException("O estoque mínimo deve ser zero ou maior.");
        if (vazio(form.unidade()) || form.unidade().trim().length() > 12)
            throw new IllegalArgumentException("Informe uma unidade de venda de até 12 caracteres.");
    }

    private boolean vazio(String valor) {
        return valor == null || valor.isBlank();
    }
}
