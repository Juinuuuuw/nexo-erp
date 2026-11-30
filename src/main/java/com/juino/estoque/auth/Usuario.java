package com.juino.estoque.auth;

public record Usuario(Long id, String nome, String email, String papel, Long grupoId) {
}
