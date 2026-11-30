package com.juino.estoque.venda;

import java.math.BigDecimal;

public record VendaResult(Long id, int unidades, BigDecimal subtotal,
    BigDecimal desconto, BigDecimal total, String pagamento, BigDecimal troco) {
}
