package br.com.unipds.cardapio.database;

import br.com.unipds.cardapio.model.ItemCardapio;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class Database {

    private final Map<Long, ItemCardapio> itens = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong(0);

    public Database() {
        seed();
    }

    private void seed() {
        adicionar(new ItemCardapio(
                null,
                "Refresco do Chaves",
                "Suco de tamarindo que parece de limão e tem gosto de morango",
                "BEBIDAS",
                new BigDecimal("5.99")
        ));
        adicionar(new ItemCardapio(
                null,
                "Sanduíche de Presunto",
                "Pão francês crocante com presunto selecionado",
                "LANCHES",
                new BigDecimal("12.50")
        ));
        adicionar(new ItemCardapio(
                null,
                "Churros da Dona Florinda",
                "Churros tradicional recheado com doce de leite",
                "SOBREMESAS",
                new BigDecimal("9.00")
        ));
    }

    public List<ItemCardapio> listarTodos() {
        return itens.values().stream()
                .sorted(Comparator.comparing(ItemCardapio::id))
                .toList();
    }

    public int totalItens() {
        return itens.size();
    }

    public ItemCardapio adicionar(ItemCardapio item) {
        if (item == null) {
            throw new IllegalArgumentException("Item do cardápio não pode ser nulo.");
        }
        long id = sequence.incrementAndGet();
        ItemCardapio salvo = new ItemCardapio(
                id,
                item.nome(),
                item.descricao(),
                item.categoria(),
                item.preco()
        );
        itens.put(id, salvo);
        return salvo;
    }

    public Optional<ItemCardapio> buscarPorId(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(itens.get(id));
    }

    public Optional<ItemCardapio> removerPorId(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(itens.remove(id));
    }

    public Optional<ItemCardapio> alterarPreco(Long id, BigDecimal novoPreco) {
        if (id == null) {
            return Optional.empty();
        }
        if (novoPreco == null || novoPreco.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("O campo 'preco' deve ser um valor numérico não negativo.");
        }
        ItemCardapio atualizado = itens.computeIfPresent(id, (key, atual) -> new ItemCardapio(
                atual.id(),
                atual.nome(),
                atual.descricao(),
                atual.categoria(),
                novoPreco
        ));
        return Optional.ofNullable(atualizado);
    }
}
