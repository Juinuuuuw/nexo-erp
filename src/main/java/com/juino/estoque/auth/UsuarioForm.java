package com.juino.estoque.auth;

public record UsuarioForm(String nome, String email, String senha, String papel, Long grupoId) {
}
