package de.lunchrunner.backend.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PopularityTest {

    private static OrderCalculator.Item item(UUID id, String name, int qty) {
        return new OrderCalculator.Item(id, name, "Stück", BigDecimal.ONE, qty, List.of(), BigDecimal.ONE, BigDecimal.ONE);
    }

    @Test
    void zaehltMengenUeberMehrereBestellungen() {
        UUID skyr = UUID.randomUUID();
        UUID brot = UUID.randomUUID();
        UUID salat = UUID.randomUUID();
        List<Popularity.Ranked> ranked = Popularity.rank(List.of(
                List.of(item(skyr, "Skyr", 2), item(brot, "Brötchen", 1)),
                List.of(item(skyr, "Skyr", 1), item(salat, "Salat", 1))), 10);
        assertThat(ranked).hasSize(3);
        assertThat(ranked.get(0).productName()).isEqualTo("Skyr");
        assertThat(ranked.get(0).quantity()).isEqualTo(3);
    }

    @Test
    void begrenztAufLimit() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertThat(Popularity.rank(List.of(List.of(item(a, "A", 2), item(b, "B", 1))), 1)).hasSize(1);
    }

    @Test
    void leereBestellungenErgebenLeereListe() {
        assertThat(Popularity.rank(List.of(), 8)).isEmpty();
    }
}
