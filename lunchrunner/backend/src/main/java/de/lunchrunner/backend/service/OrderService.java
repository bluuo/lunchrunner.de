package de.lunchrunner.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.lunchrunner.backend.config.AppProperties;
import de.lunchrunner.backend.domain.OrderEntity;
import de.lunchrunner.backend.domain.ProductEntity;
import de.lunchrunner.backend.model.OrderCalculator;
import de.lunchrunner.backend.model.OrderCalculator.ItemRequest;
import de.lunchrunner.backend.model.OrderCalculator.ProductSnapshot;
import de.lunchrunner.backend.model.Options;
import de.lunchrunner.backend.model.OrderWindow;
import de.lunchrunner.backend.model.Popularity;
import de.lunchrunner.backend.model.ShoppingList;
import de.lunchrunner.backend.repo.*;
import de.lunchrunner.backend.web.ApiException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    public record OrderDto(UUID id, String customerName, LocalDate date, List<OrderCalculator.Item> items,
                           java.math.BigDecimal total, boolean mine) {}

    private final OrderRepository orders;
    private final ProductRepository products;
    private final IdentityService identity;
    private final SettingsService settings;
    private final ObjectMapper mapper;
    private final ZoneId zone;

    public OrderService(OrderRepository orders, ProductRepository products, IdentityService identity,
                        SettingsService settings, ObjectMapper mapper, AppProperties props) {
        this.orders = orders;
        this.products = products;
        this.identity = identity;
        this.settings = settings;
        this.mapper = mapper;
        this.zone = ZoneId.of(props.timezone());
    }

    public LocalDate today() {
        return ZonedDateTime.now(zone).toLocalDate();
    }

    public List<OrderDto> list(LocalDate date, UUID viewer) {
        return orders.findByOrderDateOrderByCustomerNameAsc(date).stream()
                .map(o -> toDto(o, viewer))
                .toList();
    }

    public OrderDto mine(LocalDate date, UUID deviceId) {
        return orders.findFirstByDeviceIdAndOrderDate(deviceId, date).map(o -> toDto(o, deviceId)).orElse(null);
    }

    public List<Popularity.Ranked> popular(int days, int limit) {
        int window = Math.min(Math.max(days, 1), 365);
        LocalDate from = today().minusDays(window);
        List<List<OrderCalculator.Item>> all = orders.findByOrderDateGreaterThanEqual(from).stream()
                .map(this::items)
                .toList();
        return Popularity.rank(all, Math.min(Math.max(limit, 1), 50));
    }

    public ShoppingList.Summary summary(LocalDate date) {
        List<List<OrderCalculator.Item>> all = orders.findByOrderDateOrderByCustomerNameAsc(date).stream()
                .map(this::items)
                .toList();
        return ShoppingList.build(all);
    }

    @Transactional
    public OrderDto create(UUID deviceId, List<ItemRequest> requests) {
        requireOpen();
        String name = identity.nameFor(deviceId);
        if (name == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bitte zuerst deinen Namen angeben.");
        }
        LocalDate date = today();
        if (orders.findFirstByDeviceIdAndOrderDate(deviceId, date).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Du hast heute schon bestellt. Du kannst deine Bestellung ändern.");
        }
        OrderCalculator.Result result = calculate(requests);
        OrderEntity saved = orders.save(new OrderEntity(UUID.randomUUID(), deviceId, name, toJson(result.items()),
                result.total(), date));
        return toDto(saved, deviceId);
    }

    @Transactional
    public OrderDto update(UUID orderId, UUID deviceId, List<ItemRequest> requests) {
        OrderEntity order = ownOpenOrder(orderId, deviceId);
        OrderCalculator.Result result = calculate(requests);
        order.setItems(toJson(result.items()));
        order.setTotalGross(result.total());
        orders.save(order);
        return toDto(order, deviceId);
    }

    @Transactional
    public void delete(UUID orderId, UUID deviceId) {
        OrderEntity order = ownOpenOrder(orderId, deviceId);
        orders.delete(order);
    }

    private OrderEntity ownOpenOrder(UUID orderId, UUID deviceId) {
        OrderEntity order = orders.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bestellung nicht gefunden."));
        if (!order.getDeviceId().equals(deviceId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Nur die eigene Bestellung kann geändert werden.");
        }
        if (!order.getOrderDate().equals(today())) {
            throw new ApiException(HttpStatus.CONFLICT, "Diese Bestellung ist abgeschlossen.");
        }
        requireOpen();
        return order;
    }

    private void requireOpen() {
        OrderWindow.State state = settings.windowState(ZonedDateTime.now(zone));
        if (!state.open()) {
            throw new ApiException(HttpStatus.CONFLICT, state.message());
        }
    }

    private OrderCalculator.Result calculate(List<ItemRequest> requests) {
        List<UUID> ids = requests == null ? List.of() : requests.stream()
                .map(ItemRequest::productId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, ProductSnapshot> snapshots = new HashMap<>();
        for (ProductEntity p : products.findAllById(ids)) {
            snapshots.put(p.getId(), snapshot(p));
        }
        return OrderCalculator.calculate(requests, snapshots);
    }

    private ProductSnapshot snapshot(ProductEntity p) {
        return new ProductSnapshot(p.getId(), p.getName(), p.getUnit(), p.getPriceGross(), p.isActive(), parseOptions(p.getOptionsDefinition()));
    }

    private Options.Definition parseOptions(String json) {
        try {
            return mapper.readValue(json, Options.Definition.class);
        } catch (Exception e) {
            return Options.Definition.empty();
        }
    }

    private OrderDto toDto(OrderEntity order, UUID viewer) {
        return new OrderDto(order.getId(), order.getCustomerName(), order.getOrderDate(), items(order),
                order.getTotalGross(), order.getDeviceId().equals(viewer));
    }

    private List<OrderCalculator.Item> items(OrderEntity order) {
        try {
            return mapper.readValue(order.getItems(), new TypeReference<List<OrderCalculator.Item>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Bestellung ist beschädigt: " + order.getId(), e);
        }
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
