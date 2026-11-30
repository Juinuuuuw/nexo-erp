package com.juino.estoque.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class Database {
    private final String url;
    private final String user;
    private final String password;

    public Database(@Value("${app.db.url}") String url,
                    @Value("${app.db.user}") String user,
                    @Value("${app.db.password}") String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }
}
