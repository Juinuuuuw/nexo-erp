package com.juino.estoque.venda;

import com.juino.estoque.auth.GrupoContext;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vendas")
public class VendaController {
    private final VendaService service;
    public VendaController(VendaService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VendaResult vender(@RequestBody VendaForm form, HttpSession session) throws SQLException {
        return service.vender(form, GrupoContext.atual(session));
    }
}
