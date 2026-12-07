package br.com.unipds.cardapio.model;

import java.math.BigDecimal;

public record ItemCardapio(
        Long id,
        String nome,
        String descricao,
        String categoria,
        BigDecimal preco
) {
    public ItemCardapio {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("O campo 'nome' é obrigatório.");
        }
        if (preco == null || preco.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("O campo 'preco' deve ser um valor numérico não negativo.");
        }
        descricao = (descricao == null) ? "" : descricao.trim();
        categoria = (categoria == null || categoria.isBlank()) ? "GERAL" : categoria.trim().toUpperCase();
        nome = nome.trim();
    }
}
