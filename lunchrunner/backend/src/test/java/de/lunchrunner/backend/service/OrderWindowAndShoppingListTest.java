package de.lunchrunner.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import de.lunchrunner.backend.model.OrderWindow;
import de.lunchrunner.backend.model.OrderWindow.State;
import de.lunchrunner.backend.model.ShoppingList;
import de.lunchrunner.backend.model.OrderCalculator;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderWindowAndShoppingListTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Set<DayOfWeek> TUE_WED = EnumSet.of(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY);
    private static final LocalTime CUTOFF = LocalTime.of(11, 30);

    // 22.12.2026 ist ein Dienstag
    private static ZonedDateTime at(String iso) {
        return ZonedDateTime.parse(iso).withZoneSameInstant(BERLIN);
    }

    @Test
    void dienstagVormittagIstOffen() {
        State s = OrderWindow.evaluate(at("2026-12-22T10:15:00+01:00"), "auto", TUE_WED, CUTOFF);
        assertThat(s.open()).isTrue();
        assertThat(s.message()).contains("11:30");
    }

    @Test
    void dienstagNachAnnahmeschlussIstZu() {
        State s = OrderWindow.evaluate(at("2026-12-22T11:45:00+01:00"), "auto", TUE_WED, CUTOFF);
        assertThat(s.open()).isFalse();
        assertThat(s.message()).contains("Mittwoch");
    }

    @Test
    void donnerstagIstZuUndNaechsterTerminIstMontagsdienstag() {
        State s = OrderWindow.evaluate(at("2026-12-24T09:00:00+01:00"), "auto", TUE_WED, CUTOFF);
        assertThat(s.open()).isFalse();
        assertThat(s.message()).contains("Dienstag");
    }

    @Test
    void manuellerModusUeberschreibtDenPlan() {
        assertThat(OrderWindow.evaluate(at("2026-12-24T09:00:00+01:00"), "open", TUE_WED, CUTOFF).open()).isTrue();
        assertThat(OrderWindow.evaluate(at("2026-12-22T10:00:00+01:00"), "closed", TUE_WED, CUTOFF).open()).isFalse();
    }

    @Test
    void parstTagesKuerzelUndUhrzeit() {
        assertThat(OrderWindow.parseDays("TUE, WED")).containsExactlyInAnyOrder(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY);
        assertThat(OrderWindow.parseDays("")).isEmpty();
        assertThat(OrderWindow.parseCutoff("11:30")).isEqualTo(CUTOFF);
    }

    @Test
    void einkaufslisteAggregiertGleicheProdukte() {
        OrderCalculator.SelectedOption knoblauch = new OrderCalculator.SelectedOption("sauce", "Sauce", "Knoblauch", new BigDecimal("0.50"));
        OrderCalculator.Item doener2 = new OrderCalculator.Item(UUID.randomUUID(), "Döner", "Stück", new BigDecimal("6.50"), 2,
                List.of(knoblauch), new BigDecimal("7.00"), new BigDecimal("14.00"));
        OrderCalculator.Item doener1 = new OrderCalculator.Item(UUID.randomUUID(), "Döner", "Stück", new BigDecimal("6.50"), 1,
                List.of(), new BigDecimal("6.50"), new BigDecimal("6.50"));
        OrderCalculator.Item salat = new OrderCalculator.Item(UUID.randomUUID(), "Salat", "350 g", new BigDecimal("4.20"), 1,
                List.of(), new BigDecimal("4.20"), new BigDecimal("4.20"));

        ShoppingList.Summary summary = ShoppingList.build(List.of(List.of(doener2), List.of(doener1, salat)));

        assertThat(summary.orderCount()).isEqualTo(2);
        assertThat(summary.itemCount()).isEqualTo(4);
        assertThat(summary.total()).isEqualByComparingTo("24.70");
        assertThat(summary.rows()).hasSize(3);
        ShoppingList.Row first = summary.rows().get(0);
        assertThat(first.productName()).isEqualTo("Döner");
        assertThat(first.optionsText()).isEmpty();
        assertThat(first.quantity()).isEqualTo(1);
    }
}
