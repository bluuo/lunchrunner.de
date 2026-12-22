package de.lunchrunner.backend.model;

import de.lunchrunner.backend.web.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * Reine Preislogik: prüft Warenkorb und Optionen und berechnet Brutto-Preise in EUR.
 * Keine Datenbank, daher direkt testbar.
 */
public final class OrderCalculator {

    public static final int MAX_ITEMS = 30;
    public static final int MAX_QUANTITY = 20;

    private OrderCalculator() {}

    public record Selection(String groupId, List<String> values) {}

    public record ItemRequest(UUID productId, Integer quantity, List<Selection> options) {}

    public record ProductSnapshot(UUID id, String name, String unit, BigDecimal price, boolean active,
                                  Options.Definition options) {}

    public record SelectedOption(String groupId, String groupLabel, String valueLabel, BigDecimal priceDelta) {}

    /** Gespeicherte Position: Preis-Snapshot zum Bestellzeitpunkt. */
    public record Item(UUID productId, String productName, String unit, BigDecimal unitBasePrice, int quantity,
                       List<SelectedOption> options, BigDecimal unitTotal, BigDecimal lineTotal) {}

    public record Result(List<Item> items, BigDecimal total) {}

    public static Result calculate(List<ItemRequest> requests, Map<UUID, ProductSnapshot> products) {
        if (requests == null || requests.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Der Warenkorb ist leer.");
        }
        if (requests.size() > MAX_ITEMS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Maximal " + MAX_ITEMS + " Positionen pro Bestellung.");
        }
        List<Item> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (ItemRequest request : requests) {
            ProductSnapshot product = request.productId() == null ? null : products.get(request.productId());
            if (product == null || !product.active()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Ein Produkt ist nicht (mehr) verfügbar.");
            }
            int quantity = request.quantity() == null ? 0 : request.quantity();
            if (quantity < 1 || quantity > MAX_QUANTITY) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Menge für " + product.name() + " muss zwischen 1 und " + MAX_QUANTITY + " liegen.");
            }
            List<SelectedOption> selected = resolveOptions(product, request.options());
            BigDecimal unitTotal = product.price();
            for (SelectedOption option : selected) {
                unitTotal = unitTotal.add(option.priceDelta());
            }
            unitTotal = money(unitTotal);
            BigDecimal lineTotal = money(unitTotal.multiply(BigDecimal.valueOf(quantity)));
            items.add(new Item(product.id(), product.name(), product.unit(), money(product.price()), quantity,
                    selected, unitTotal, lineTotal));
            total = total.add(lineTotal);
        }
        return new Result(List.copyOf(items), money(total));
    }

    static List<SelectedOption> resolveOptions(ProductSnapshot product, List<Selection> selections) {
        Map<String, Options.Group> groups = new HashMap<>();
        for (Options.Group group : product.options().groups()) {
            groups.put(group.id(), group);
        }
        Map<String, List<String>> chosen = new HashMap<>();
        if (selections != null) {
            Set<String> seen = new HashSet<>();
            for (Selection selection : selections) {
                if (selection == null || selection.groupId() == null || !groups.containsKey(selection.groupId())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Unbekannte Option.");
                }
                if (!seen.add(selection.groupId())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Option doppelt ausgewählt.");
                }
                chosen.put(selection.groupId(), selection.values() == null ? List.of() : selection.values());
            }
        }
        List<SelectedOption> result = new ArrayList<>();
        for (Options.Group group : product.options().groups()) {
            List<String> values = chosen.getOrDefault(group.id(), List.of());
            if (group.required() && values.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Bitte wähle: " + group.label() + " (" + product.name() + ").");
            }
            if (Options.Group.SINGLE.equals(group.type()) && values.size() > 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Bei " + group.label() + " nur eine Auswahl möglich.");
            }
            for (String label : values) {
                Options.Value value = group.values().stream()
                        .filter(v -> v.label().equals(label))
                        .findFirst()
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Ungültige Auswahl: " + label));
                result.add(new SelectedOption(group.id(), group.label(), value.label(), money(value.priceDelta())));
            }
        }
        return result;
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
