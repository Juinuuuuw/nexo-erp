package com.juino.estoque.nfe;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.juino.estoque.auth.GrupoContext;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/nfe")
public class NfeController {
    private final NfeService service;
    private final ObjectMapper mapper;
    public NfeController(NfeService service, ObjectMapper mapper) { this.service = service; this.mapper = mapper; }

    @GetMapping
    public List<NfeService.NotaImportada> listar(HttpSession session) throws SQLException {
        return service.listar(GrupoContext.atual(session));
    }

    @PostMapping("/preview")
    public NfeService.Preview preview(@RequestParam("arquivo") MultipartFile arquivo,
        HttpSession session) throws Exception {
        return service.preview(arquivo, GrupoContext.atual(session));
    }

    @PostMapping("/importar")
    @ResponseStatus(HttpStatus.CREATED)
    public NfeImportResult importar(@RequestParam("arquivo") MultipartFile arquivo,
        @RequestParam("opcoes") String opcoes, HttpSession session) throws Exception {
        List<NfeService.Opcao> escolhas;
        try { escolhas = mapper.readValue(opcoes, new TypeReference<>() {}); }
        catch (Exception error) { throw new IllegalArgumentException("Opções de importação inválidas."); }
        return service.importar(arquivo, escolhas, GrupoContext.atual(session));
    }
}
