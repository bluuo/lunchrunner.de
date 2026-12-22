package de.lunchrunner.backend.model;

import java.math.BigDecimal;
import java.util.List;

/** Produktoptionen: Gruppen mit Einzel- oder Mehrfachauswahl und Aufpreisen. */
public final class Options {

    private Options() {}

    public record Value(String label, BigDecimal priceDelta) {}

    public record Group(String id, String label, String type, boolean required, List<Value> values) {
        public static final String SINGLE = "single";
        public static final String MULTI = "multi";
    }

    public record Definition(List<Group> groups) {
        public Definition {
            groups = groups == null ? List.of() : List.copyOf(groups);
        }

        public static Definition empty() {
            return new Definition(List.of());
        }
    }
}
