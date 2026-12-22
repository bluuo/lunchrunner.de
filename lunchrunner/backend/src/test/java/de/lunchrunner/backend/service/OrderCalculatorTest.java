package de.lunchrunner.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.lunchrunner.backend.model.OrderCalculator;
import de.lunchrunner.backend.model.OrderCalculator.ItemRequest;
import de.lunchrunner.backend.model.OrderCalculator.ProductSnapshot;
import de.lunchrunner.backend.model.OrderCalculator.Selection;
import de.lunchrunner.backend.model.Options;
import de.lunchrunner.backend.web.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderCalculatorTest {

    private static final UUID DOENER = UUID.randomUUID();
    private static final UUID SALAT = UUID.randomUUID();
    private static final UUID INAKTIV = UUID.randomUUID();

    private static final Options.Definition DOENER_OPTIONS = new Options.Definition(List.of(
            new Options.Group("sauce", "Sauce", Options.Group.SINGLE, true, List.of(
                    new Options.Value("Ketchup", BigDecimal.ZERO),
                    new Options.Value("Knoblauch", new BigDecimal("0.50")))),
            new Options.Group("extras", "Extras", Options.Group.MULTI, false, List.of(
                    new Options.Value("Käse", new BigDecimal("0.80")),
                    new Options.Value("Scharf", new BigDecimal("0.30"))))));

    private static final Map<UUID, ProductSnapshot> PRODUCTS = Map.of(
            DOENER, new ProductSnapshot(DOENER, "Döner", "Stück", new BigDecimal("6.50"), true, DOENER_OPTIONS),
            SALAT, new ProductSnapshot(SALAT, "Salat", "350 g", new BigDecimal("4.20"), true, Options.Definition.empty()),
            INAKTIV, new ProductSnapshot(INAKTIV, "Alt", "Stück", new BigDecimal("1.00"), false, Options.Definition.empty()));

    @Test
    void berechnetPreisMitOptionenUndMenge() {
        ItemRequest doener = new ItemRequest(DOENER, 2, List.of(
                new Selection("sauce", List.of("Knoblauch")),
                new Selection("extras", List.of("Käse", "Scharf"))));
        OrderCalculator.Result result = OrderCalculator.calculate(List.of(doener), PRODUCTS);

        // (6,50 + 0,50 + 0,80 + 0,30) = 8,10 pro Stück, 2 Stück = 16,20
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).unitTotal()).isEqualByComparingTo("8.10");
        assertThat(result.items().get(0).lineTotal()).isEqualByComparingTo("16.20");
        assertThat(result.total()).isEqualByComparingTo("16.20");
    }

    @Test
    void summiertMehrereProdukte() {
        OrderCalculator.Result result = OrderCalculator.calculate(List.of(
                new ItemRequest(DOENER, 1, List.of(new Selection("sauce", List.of("Ketchup")))),
                new ItemRequest(SALAT, 3, List.of())), PRODUCTS);

        assertThat(result.total()).isEqualByComparingTo("19.10"); // 6,50 + 3 * 4,20
    }

    @Test
    void lehnetLeerenWarenkorbAb() {
        assertThatThrownBy(() -> OrderCalculator.calculate(List.of(), PRODUCTS))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void lehnetInaktivesProduktAb() {
        assertThatThrownBy(() -> OrderCalculator.calculate(List.of(new ItemRequest(INAKTIV, 1, List.of())), PRODUCTS))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("nicht");
    }

    @Test
    void verlangtPflichtauswahl() {
        assertThatThrownBy(() -> OrderCalculator.calculate(List.of(new ItemRequest(DOENER, 1, List.of())), PRODUCTS))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Sauce");
    }

    @Test
    void lehnetZweiAuswahlenBeiEinzelauswahlAb() {
        assertThatThrownBy(() -> OrderCalculator.calculate(List.of(new ItemRequest(DOENER, 1, List.of(
                new Selection("sauce", List.of("Ketchup", "Knoblauch"))))), PRODUCTS))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void lehnetUnbekannteOptionAb() {
        assertThatThrownBy(() -> OrderCalculator.calculate(List.of(new ItemRequest(DOENER, 1, List.of(
                new Selection("sauce", List.of("Mayo"))))), PRODUCTS))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void lehnetMengeAusserhalbDesBereichsAb() {
        assertThatThrownBy(() -> OrderCalculator.calculate(List.of(new ItemRequest(SALAT, 0, List.of())), PRODUCTS))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> OrderCalculator.calculate(List.of(new ItemRequest(SALAT, 21, List.of())), PRODUCTS))
                .isInstanceOf(ApiException.class);
    }
}
