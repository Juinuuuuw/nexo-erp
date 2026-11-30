package com.juino.estoque.produto;

import java.math.BigDecimal;

public record ProdutoForm(String nome, String sku, String categoria,
                          BigDecimal preco, Integer quantidade, Integer minimo, String unidade) {
    public ProdutoForm(String nome, String sku, String categoria,
                       BigDecimal preco, Integer quantidade, Integer minimo) {
        this(nome, sku, categoria, preco, quantidade, minimo, "UN");
    }
}
