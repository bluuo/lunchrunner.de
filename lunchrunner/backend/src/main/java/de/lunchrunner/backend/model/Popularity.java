package de.lunchrunner.backend.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Zählt, wie oft ein Produkt in den Bestellungen vorkommt (Summe der Mengen). */
public final class Popularity {

    private Popularity() {}

    public record Ranked(UUID productId, String productName, int quantity) {}

    public static List<Ranked> rank(List<List<OrderCalculator.Item>> orders, int limit) {
        Map<UUID, Integer> counts = new HashMap<>();
        Map<UUID, String> names = new HashMap<>();
        for (List<OrderCalculator.Item> items : orders) {
            for (OrderCalculator.Item item : items) {
                counts.merge(item.productId(), item.quantity(), Integer::sum);
                names.putIfAbsent(item.productId(), item.productName());
            }
        }
        List<Ranked> result = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : counts.entrySet()) {
            result.add(new Ranked(entry.getKey(), names.get(entry.getKey()), entry.getValue()));
        }
        result.sort(Comparator.comparingInt(Ranked::quantity).reversed()
                .thenComparing(Ranked::productName, Comparator.nullsLast(Comparator.naturalOrder())));
        return result.stream().limit(Math.max(0, limit)).toList();
    }
}
