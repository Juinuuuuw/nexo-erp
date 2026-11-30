package com.juino.estoque.venda;

import java.util.List;
import java.math.BigDecimal;

public record VendaForm(String pagamento, BigDecimal desconto, BigDecimal recebido,
    List<VendaItemForm> itens) {
}
