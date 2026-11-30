package com.juino.estoque.movimento;

import java.time.LocalDateTime;

public record Movimento(Long id, String produtoNome, String tipo, String origem,
    String referencia, int quantidade, LocalDateTime criadaEm) {
}
