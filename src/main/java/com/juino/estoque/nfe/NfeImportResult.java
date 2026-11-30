package com.juino.estoque.nfe;

import java.util.List;

public record NfeImportResult(Long id, String numero, String fornecedor, int itens, int unidades,
    List<Long> produtoIds) {
}
