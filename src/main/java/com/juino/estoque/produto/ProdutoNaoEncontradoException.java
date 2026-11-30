package com.juino.estoque.produto;

public class ProdutoNaoEncontradoException extends RuntimeException {
    public ProdutoNaoEncontradoException(long id) {
        super("Produto " + id + " não encontrado.");
    }
}
