package com.juino.estoque.produto;

import java.math.BigDecimal;

public record Resumo(long totalProdutos, long unidadesEmEstoque,
                     long abaixoDoMinimo, BigDecimal valorTotal) {
}
