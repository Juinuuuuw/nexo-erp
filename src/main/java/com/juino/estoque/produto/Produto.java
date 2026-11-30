package com.juino.estoque.produto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Produto(Long id, String nome, String sku, String categoria,
                      BigDecimal preco, int quantidade, int minimo, String unidade,
                      LocalDateTime criadoEm) {
}
