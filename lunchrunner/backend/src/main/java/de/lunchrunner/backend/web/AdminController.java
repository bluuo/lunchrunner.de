package de.lunchrunner.backend.web;

import de.lunchrunner.backend.service.FeedbackService;
import de.lunchrunner.backend.service.FeedbackService.FeedbackDto;
import de.lunchrunner.backend.service.OrderService;
import de.lunchrunner.backend.service.ProductService;
import de.lunchrunner.backend.service.ProductService.ProductDto;
import de.lunchrunner.backend.service.ProductService.ProductRequest;
import de.lunchrunner.backend.service.SettingsService;
import de.lunchrunner.backend.service.UploadService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Admin-Bereich. Jeder Endpunkt braucht ein Keycloak-Token mit der Rolle lunchrunner-admin (siehe SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final ProductService products;
    private final UploadService uploads;
    private final SettingsService settings;
    private final FeedbackService feedback;
    private final OrderService orders;

    public AdminController(ProductService products, UploadService uploads, SettingsService settings,
                           FeedbackService feedback, OrderService orders) {
        this.products = products;
        this.uploads = uploads;
        this.settings = settings;
        this.feedback = feedback;
        this.orders = orders;
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("username", jwt.getClaimAsString("preferred_username"));
        result.put("name", jwt.getClaimAsString("name"));
        return result;
    }

    @GetMapping("/products")
    public List<ProductDto> listProducts() {
        return products.listAll();
    }

    @PostMapping("/products")
    public ResponseEntity<ProductDto> createProduct(@Valid @RequestBody ProductRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(products.create(body));
    }

    @PutMapping("/products/{id}")
    public ProductDto updateProduct(@PathVariable UUID id, @Valid @RequestBody ProductRequest body) {
        return products.update(id, body);
    }

    /** Löschen = deaktivieren, damit alte Bestellungen erhalten bleiben. */
    @DeleteMapping("/products/{id}")
    public ResponseEntity<Void> deactivateProduct(@PathVariable UUID id) {
        products.deactivate(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/products/{id}/image", consumes = "multipart/form-data")
    public ProductDto uploadImage(@PathVariable UUID id, @RequestParam("file") MultipartFile file) {
        String url = uploads.store(file);
        return products.setImage(id, url);
    }

    @GetMapping("/settings")
    public Map<String, String> getSettings() {
        return settings.all();
    }

    @PutMapping("/settings")
    public Map<String, String> updateSettings(@RequestBody Map<String, String> values) {
        return settings.update(values);
    }

    @GetMapping("/feedback")
    public List<FeedbackDto> listFeedback() {
        return feedback.list();
    }

    @PostMapping("/feedback/{id}/handled")
    public FeedbackDto handled(@PathVariable UUID id, @RequestBody Map<String, Boolean> body) {
        return feedback.setHandled(id, Boolean.TRUE.equals(body.get("handled")));
    }

    @GetMapping("/orders")
    public Object orders(@RequestParam(required = false) LocalDate date) {
        return orders.list(date == null ? orders.today() : date, null);
    }
}
