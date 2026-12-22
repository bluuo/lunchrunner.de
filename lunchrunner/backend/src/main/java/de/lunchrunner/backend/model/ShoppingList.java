package de.lunchrunner.backend.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Aggregiert alle Bestellungen eines Tages zur Einkaufsliste für den Lunchrunner. */
public final class ShoppingList {

    private ShoppingList() {}

    public record Row(String productName, String unit, String optionsText, int quantity, BigDecimal total) {}

    public record Summary(List<Row> rows, BigDecimal total, int orderCount, int itemCount) {}

    public static Summary build(List<List<OrderCalculator.Item>> ordersItems) {
        Map<String, Row> grouped = new LinkedHashMap<>();
        int orderCount = 0;
        int itemCount = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (List<OrderCalculator.Item> items : ordersItems) {
            orderCount++;
            for (OrderCalculator.Item item : items) {
                String optionsText = item.options().stream()
                        .map(OrderCalculator.SelectedOption::valueLabel)
                        .sorted()
                        .collect(Collectors.joining(", "));
                String key = item.productName() + "|" + item.unit() + "|" + optionsText;
                Row existing = grouped.get(key);
                int qty = item.quantity() + (existing == null ? 0 : existing.quantity());
                BigDecimal lineTotal = item.lineTotal().add(existing == null ? BigDecimal.ZERO : existing.total());
                grouped.put(key, new Row(item.productName(), item.unit(), optionsText, qty, OrderCalculator.money(lineTotal)));
                itemCount += item.quantity();
                total = total.add(item.lineTotal());
            }
        }
        List<Row> rows = new ArrayList<>(grouped.values());
        rows.sort(Comparator.comparing(Row::productName).thenComparing(Row::optionsText));
        return new Summary(rows, OrderCalculator.money(total), orderCount, itemCount);
    }
}
