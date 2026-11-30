package com.juino.estoque.produto;

import static org.assertj.core.api.Assertions.assertThat;

import com.juino.estoque.auth.LoginForm;
import com.juino.estoque.auth.Usuario;
import com.juino.estoque.auth.UsuarioForm;
import com.juino.estoque.auth.Grupo;
import com.juino.estoque.nfe.NfeService;
import com.juino.estoque.nfe.NfeImportResult;
import com.juino.estoque.venda.VendaForm;
import com.juino.estoque.venda.VendaItemForm;
import com.juino.estoque.venda.VendaResult;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "app.db.url=jdbc:h2:mem:flow;DB_CLOSE_DELAY=-1")
class ProdutoFlowTest {
    @Autowired TestRestTemplate http;
    @LocalServerPort int port;

    private String url(String path) { return "http://localhost:" + port + "/api" + path; }

    private String login(String email, String senha) {
        ResponseEntity<Usuario> response = http.postForEntity(url("/auth/login"),
            new LoginForm(email, senha), Usuario.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";", 2)[0];
    }

    private <T> ResponseEntity<T> call(String cookie, HttpMethod method, String path,
        Object body, Class<T> type) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, cookie);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(url(path), method, new HttpEntity<>(body, headers), type);
    }

    @Test
    void loginCrudNfeVendaEPermissoes() {
        assertThat(http.getForEntity(url("/produtos"), String.class).getStatusCode())
            .isEqualTo(HttpStatus.UNAUTHORIZED);
        String admin = login("admin@nexo.local", "admin123");
        ResponseEntity<Usuario> newUser = call(admin, HttpMethod.POST, "/auth/usuarios",
            new UsuarioForm("Operador", "operador@teste.com", "senha1234", "OPERADOR", 1L), Usuario.class);
        assertThat(newUser.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String operator = login("operador@teste.com", "senha1234");
        assertThat(call(operator, HttpMethod.GET, "/auth/usuarios", null, String.class).getStatusCode())
            .isEqualTo(HttpStatus.FORBIDDEN);

        ProdutoForm novo = new ProdutoForm("Caderno", "CAD-001", "Papelaria",
            new BigDecimal("18.90"), 4, 5);
        ResponseEntity<Produto> criacao = call(operator, HttpMethod.POST, "/produtos", novo, Produto.class);
        assertThat(criacao.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Produto produto = criacao.getBody();
        assertThat(produto).isNotNull();
        assertThat(produto.id()).isPositive();
        assertThat(produto.sku()).isEqualTo("CAD-001");
        assertThat(call(operator, HttpMethod.GET, "/produtos/" + produto.id() + "/codigo-barras",
            null, String.class).getBody()).contains("<svg", "<rect");
        assertThat(call(operator, HttpMethod.POST, "/produtos", novo, String.class).getStatusCode())
            .isEqualTo(HttpStatus.CONFLICT);
        assertThat(call(operator, HttpMethod.GET, "/produtos", null, Produto[].class).getBody())
            .extracting(Produto::id).contains(produto.id());
        assertThat(call(operator, HttpMethod.GET, "/produtos/estoque-baixo?limite=4", null,
            Produto[].class).getBody()).extracting(Produto::id).contains(produto.id());
        ProdutoForm editado = new ProdutoForm("Caderno A5", "CAD-001", "Papelaria",
            new BigDecimal("19.90"), 12, 5);
        assertThat(call(operator, HttpMethod.PUT, "/produtos/" + produto.id(), editado,
            Produto.class).getBody().quantidade()).isEqualTo(12);

        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe"><NFe><infNFe Id="NFeTESTE123">
            <ide><nNF>1542</nNF></ide><emit><xNome>Fornecedor Exemplo</xNome></emit>
            <det nItem="1"><prod><cProd>CAD-001</cProd><xProd>Caderno A5</xProd>
            <uCom>CX</uCom><qCom>3.0000</qCom><vUnCom>19.90</vUnCom></prod></det>
            <det nItem="2"><prod><cProd>CHA-002</cProd><xProd>Chá Verde</xProd>
            <uCom>CX</uCom><qCom>2.0000</qCom><vUnCom>20.00</vUnCom></prod></det>
            </infNFe></NFe></nfeProc>
            """;
        HttpHeaders uploadHeaders = new HttpHeaders();
        uploadHeaders.add(HttpHeaders.COOKIE, operator);
        uploadHeaders.setContentType(MediaType.MULTIPART_FORM_DATA);
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("arquivo", new ByteArrayResource(xml.getBytes(StandardCharsets.UTF_8)) {
            @Override public String getFilename() { return "nota.xml"; }
        });
        var previewRequest = new HttpEntity<>(parts, uploadHeaders);
        ResponseEntity<NfeService.Preview> preview = http.exchange(url("/nfe/preview"),
            HttpMethod.POST, previewRequest, NfeService.Preview.class);
        assertThat(preview.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(preview.getBody().itens()).hasSize(2);
        assertThat(preview.getBody().itens().get(0).produtoSugeridoId()).isEqualTo(produto.id());
        parts.add("opcoes", "[{\"indice\":0,\"produtoId\":" + produto.id() +
            ",\"unidadeVenda\":\"UN\",\"fator\":2}," +
            "{\"indice\":1,\"produtoId\":null,\"unidadeVenda\":\"UN\",\"fator\":5}]");
        var upload = new HttpEntity<>(parts, uploadHeaders);
        ResponseEntity<NfeImportResult> importacao = http.exchange(url("/nfe/importar"),
            HttpMethod.POST, upload, NfeImportResult.class);
        assertThat(importacao.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(importacao.getBody().unidades()).isEqualTo(16);
        assertThat(http.exchange(url("/nfe/importar"), HttpMethod.POST, upload, String.class)
            .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(call(operator, HttpMethod.GET, "/produtos/" + produto.id(), null,
            Produto.class).getBody().quantidade()).isEqualTo(18);
        Produto[] aposImportacao = call(operator, HttpMethod.GET, "/produtos", null, Produto[].class).getBody();
        Produto cha = java.util.Arrays.stream(aposImportacao).filter(p -> p.sku().equals("CHA-002"))
            .findFirst().orElseThrow();
        assertThat(cha.quantidade()).isEqualTo(10);
        assertThat(cha.preco()).isEqualByComparingTo("4.00");

        VendaForm venda = new VendaForm("DINHEIRO", new BigDecimal("5.00"),
            new BigDecimal("40.00"), List.of(new VendaItemForm(produto.id(), 2)));
        ResponseEntity<VendaResult> sale = call(operator, HttpMethod.POST, "/vendas", venda, VendaResult.class);
        assertThat(sale.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(sale.getBody().total()).isEqualByComparingTo("34.80");
        assertThat(sale.getBody().troco()).isEqualByComparingTo("5.20");
        assertThat(call(operator, HttpMethod.GET, "/produtos/" + produto.id(), null,
            Produto.class).getBody().quantidade()).isEqualTo(16);
        assertThat(call(operator, HttpMethod.POST, "/vendas",
            new VendaForm("PIX", BigDecimal.ZERO, null,
                List.of(new VendaItemForm(produto.id(), 999))), String.class)
            .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(call(operator, HttpMethod.GET, "/movimentacoes", null, String.class).getBody())
            .contains("ENTRADA", "SAIDA");
        assertThat(call(operator, HttpMethod.DELETE, "/produtos/" + produto.id(), null,
            Void.class).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(call(operator, HttpMethod.GET, "/produtos/" + produto.id(), null,
            String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        Grupo novoGrupo = call(admin, HttpMethod.POST, "/auth/grupos",
            new com.juino.estoque.auth.AuthController.NomeGrupo("Filial Centro"), Grupo.class).getBody();
        assertThat(novoGrupo.id()).isPositive();
        call(admin, HttpMethod.POST, "/auth/grupo-ativo",
            new com.juino.estoque.auth.AuthController.GrupoSelecionado(novoGrupo.id()), Grupo.class);
        Produto outro = call(admin, HttpMethod.POST, "/produtos", novo, Produto.class).getBody();
        assertThat(outro.sku()).isEqualTo("CAD-001");
        assertThat(call(operator, HttpMethod.GET, "/produtos/" + outro.id(), null,
            String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
