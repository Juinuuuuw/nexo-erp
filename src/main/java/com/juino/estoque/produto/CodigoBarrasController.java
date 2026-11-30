package com.juino.estoque.produto;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.oned.Code128Writer;
import com.juino.estoque.auth.GrupoContext;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/produtos")
public class CodigoBarrasController {
    private final ProdutoService products;
    public CodigoBarrasController(ProdutoService products) { this.products = products; }

    @GetMapping(value = "/{id}/codigo-barras", produces = "image/svg+xml")
    public String svg(@PathVariable long id, HttpSession session) throws SQLException {
        long grupoId = GrupoContext.atual(session);
        products.buscar(grupoId, id);
        String codigo = "NX-" + grupoId + "-" + id;
        var matrix = new Code128Writer().encode(codigo, BarcodeFormat.CODE_128, 380, 86);
        StringBuilder svg = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"380\" height=\"86\" viewBox=\"0 0 380 86\"><rect width=\"380\" height=\"86\" fill=\"white\"/>");
        for (int x = 0; x < matrix.getWidth(); x++) {
            if (matrix.get(x, 0)) svg.append("<rect x=\"").append(x)
                .append("\" y=\"0\" width=\"1\" height=\"86\" fill=\"black\"/>");
        }
        return svg.append("</svg>").toString();
    }
}
