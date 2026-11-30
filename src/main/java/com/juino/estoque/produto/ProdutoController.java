package com.juino.estoque.produto;

import com.juino.estoque.auth.GrupoContext;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/produtos")
public class ProdutoController {
    private final ProdutoService service;

    public ProdutoController(ProdutoService service) {
        this.service = service;
    }

    @GetMapping
    public List<Produto> listar(@RequestParam(defaultValue = "") String busca, HttpSession session) throws SQLException {
        return service.listar(GrupoContext.atual(session), busca);
    }

    @GetMapping("/resumo")
    public Resumo resumo(HttpSession session) throws SQLException {
        return service.resumo(GrupoContext.atual(session));
    }

    @GetMapping("/estoque-baixo")
    public List<Produto> consultar(@RequestParam int limite, HttpSession session) throws SQLException {
        return service.consultarEstoqueBaixo(GrupoContext.atual(session), limite);
    }

    @GetMapping("/{id}")
    public Produto buscar(@PathVariable long id, HttpSession session) throws SQLException {
        return service.buscar(GrupoContext.atual(session), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Produto criar(@RequestBody ProdutoForm form, HttpSession session) throws SQLException {
        return service.criar(GrupoContext.atual(session), form);
    }

    @PutMapping("/{id}")
    public Produto atualizar(@PathVariable long id, @RequestBody ProdutoForm form, HttpSession session) throws SQLException {
        return service.atualizar(GrupoContext.atual(session), id, form);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable long id, HttpSession session) throws SQLException {
        service.excluir(GrupoContext.atual(session), id);
    }
}
