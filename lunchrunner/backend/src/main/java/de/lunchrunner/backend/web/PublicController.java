package de.lunchrunner.backend.web;

import de.lunchrunner.backend.model.OrderCalculator;
import de.lunchrunner.backend.model.Popularity;
import de.lunchrunner.backend.model.OrderWindow;
import de.lunchrunner.backend.model.ShoppingList;
import de.lunchrunner.backend.service.FeedbackService;
import de.lunchrunner.backend.service.IdentityService;
import de.lunchrunner.backend.service.IdentityService.Identity;
import de.lunchrunner.backend.service.OrderService;
import de.lunchrunner.backend.service.OrderService.OrderDto;
import de.lunchrunner.backend.service.ProductService;
import de.lunchrunner.backend.service.ProductService.ProductDto;
import de.lunchrunner.backend.service.SettingsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class PublicController {

    public static final String DEVICE_HEADER = "X-Device-Id";

    public record NameRequest(@NotBlank @Size(max = 80) String name) {}

    public record OrderRequest(List<OrderCalculator.ItemRequest> items) {}

    public record FeedbackRequest(@NotBlank String type, @Size(max = 2000) String message) {}

    private final ProductService products;
    private final OrderService orders;
    private final IdentityService identity;
    private final SettingsService settings;
    private final FeedbackService feedback;

    public PublicController(ProductService products, OrderService orders, IdentityService identity,
                            SettingsService settings, FeedbackService feedback) {
        this.products = products;
        this.orders = orders;
        this.identity = identity;
        this.settings = settings;
        this.feedback = feedback;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @GetMapping("/products")
    public List<ProductDto> products() {
        return products.listPublic();
    }

    @GetMapping("/products/popular")
    public List<Popularity.Ranked> popular(@RequestParam(defaultValue = "30") int days,
                                           @RequestParam(defaultValue = "8") int limit) {
        return orders.popular(days, limit);
    }

    @GetMapping("/settings")
    public Map<String, String> settings() {
        return settings.all();
    }

    @GetMapping("/window")
    public OrderWindow.State window() {
        return settings.windowState();
    }

    @GetMapping("/identity")
    public Identity identity(@RequestHeader(value = DEVICE_HEADER, required = false) String device, HttpServletRequest request) {
        if (device == null || device.isBlank()) {
            return new Identity(false, null, null);
        }
        return identity.resolve(parseDevice(device), ip(request), request.getHeader("User-Agent"));
    }

    @PutMapping("/identity")
    public Identity setName(@RequestHeader(DEVICE_HEADER) String device, @Valid @RequestBody NameRequest body,
                            HttpServletRequest request) {
        return identity.setName(parseDevice(device), body.name(), ip(request), request.getHeader("User-Agent"));
    }

    @GetMapping("/orders")
    public List<OrderDto> orders(@RequestParam(required = false) LocalDate date,
                                 @RequestHeader(value = DEVICE_HEADER, required = false) String device) {
        return orders.list(date == null ? orders.today() : date, device == null ? null : parseDevice(device));
    }

    @GetMapping("/orders/mine")
    public ResponseEntity<OrderDto> mine(@RequestParam(required = false) LocalDate date,
                                         @RequestHeader(DEVICE_HEADER) String device) {
        OrderDto dto = orders.mine(date == null ? orders.today() : date, parseDevice(device));
        return dto == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(dto);
    }

    @GetMapping("/orders/summary")
    public ShoppingList.Summary summary(@RequestParam(required = false) LocalDate date) {
        return orders.summary(date == null ? orders.today() : date);
    }

    @PostMapping("/orders")
    public ResponseEntity<OrderDto> create(@RequestHeader(DEVICE_HEADER) String device, @RequestBody OrderRequest body) {
        OrderDto dto = orders.create(parseDevice(device), body == null ? null : body.items());
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @PutMapping("/orders/{id}")
    public OrderDto update(@PathVariable UUID id, @RequestHeader(DEVICE_HEADER) String device,
                           @RequestBody OrderRequest body) {
        return orders.update(id, parseDevice(device), body == null ? null : body.items());
    }

    @DeleteMapping("/orders/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestHeader(DEVICE_HEADER) String device) {
        orders.delete(id, parseDevice(device));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/feedback")
    public ResponseEntity<FeedbackService.FeedbackDto> feedback(
            @RequestHeader(value = DEVICE_HEADER, required = false) String device,
            @RequestBody FeedbackRequest body) {
        UUID deviceId = device == null || device.isBlank() ? null : parseDevice(device);
        return ResponseEntity.status(HttpStatus.CREATED).body(feedback.create(deviceId, body.type(), body.message()));
    }

    static UUID parseDevice(String raw) {
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ungültige Geräte-ID.");
        }
    }

    static String ip(HttpServletRequest request) {
        // Hinter Plesk/nginx liefert forward-headers-strategy=native die echte Client-IP.
        return request.getRemoteAddr();
    }
}
