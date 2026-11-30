package com.juino.estoque.auth;

import jakarta.servlet.http.HttpSession;

public final class GrupoContext {
    private GrupoContext() {}

    public static long atual(HttpSession session) {
        Usuario user = (Usuario) session.getAttribute("usuario");
        if ("ADMIN".equals(user.papel())) {
            Long active = (Long) session.getAttribute("grupoAtivo");
            if (active != null) return active;
        }
        return user.grupoId();
    }
}
