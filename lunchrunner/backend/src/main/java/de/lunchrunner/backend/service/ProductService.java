package de.lunchrunner.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.lunchrunner.backend.domain.ProductEntity;
import de.lunchrunner.backend.model.Options;
import de.lunchrunner.backend.repo.*;
import de.lunchrunner.backend.web.ApiException;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    public static final Pattern GROUP_ID = Pattern.compile("[a-z0-9-]{1,40}");

    public record ProductDto(UUID id, String name, String description, String unit, BigDecimal price,
                             String category, String imageUrl, boolean active, int sortOrder, Options.Definition options) {}

    public record ProductRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            @NotBlank @Size(max = 30) String unit,
            @NotNull @DecimalMin("0.00") @DecimalMax("999.99") BigDecimal price,
            @Size(max = 60) String category,
            int sortOrder,
            boolean active,
            Options.Definition options) {}

    private final ProductRepository products;
    private final ObjectMapper mapper;
    private final UploadService uploads;

    public ProductService(ProductRepository products, ObjectMapper mapper, UploadService uploads) {
        this.products = products;
        this.mapper = mapper;
        this.uploads = uploads;
    }

    public List<ProductDto> listPublic() {
        return products.findByActiveTrueOrderBySortOrderAscNameAsc().stream().map(this::toDto).toList();
    }

    public List<ProductDto> listAll() {
        return products.findAllByOrderBySortOrderAscNameAsc().stream().map(this::toDto).toList();
    }

    @Transactional
    public ProductDto create(ProductRequest req) {
        ProductEntity entity = new ProductEntity(UUID.randomUUID());
        apply(entity, req);
        return toDto(products.save(entity));
    }

    @Transactional
    public ProductDto update(UUID id, ProductRequest req) {
        ProductEntity entity = find(id);
        apply(entity, req);
        return toDto(products.save(entity));
    }

    /** Produkte werden deaktiviert statt gelöscht, damit alte Bestellungen lesbar bleiben. */
    @Transactional
    public void deactivate(UUID id) {
        ProductEntity entity = find(id);
        entity.setActive(false);
        products.save(entity);
    }

    @Transactional
    public ProductDto setImage(UUID id, String imageUrl) {
        ProductEntity entity = find(id);
        String old = entity.getImagePath();
        entity.setImagePath(imageUrl);
        products.save(entity);
        uploads.deleteIfUpload(old);
        return toDto(entity);
    }

    ProductEntity find(UUID id) {
        return products.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Produkt nicht gefunden."));
    }

    private void apply(ProductEntity entity, ProductRequest req) {
        validateOptions(req.options());
        entity.setName(req.name().trim());
        entity.setDescription(blankToNull(req.description()));
        entity.setUnit(req.unit().trim());
        entity.setPriceGross(req.price().setScale(2, java.math.RoundingMode.HALF_UP));
        entity.setCategory(blankToNull(req.category()));
        entity.setSortOrder(req.sortOrder());
        entity.setActive(req.active());
        entity.setOptionsDefinition(toJson(req.options() == null ? Options.Definition.empty() : req.options()));
    }

    static void validateOptions(Options.Definition def) {
        if (def == null) {
            return;
        }
        Set<String> ids = new HashSet<>();
        for (Options.Group g : def.groups()) {
            if (g.id() == null || !GROUP_ID.matcher(g.id()).matches() || !ids.add(g.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Optionsgruppe braucht eine eindeutige ID (a-z, 0-9, -).");
            }
            if (g.label() == null || g.label().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Optionsgruppe braucht eine Bezeichnung.");
            }
            if (!Options.Group.SINGLE.equals(g.type()) && !Options.Group.MULTI.equals(g.type())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Optionstyp muss single oder multi sein.");
            }
            for (Options.Value v : g.values()) {
                if (v.label() == null || v.label().isBlank()) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Optionswert braucht eine Bezeichnung.");
                }
                if (v.priceDelta() == null || v.priceDelta().signum() < 0 || v.priceDelta().compareTo(new BigDecimal("99.99")) > 0) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Aufpreis muss zwischen 0 und 99,99 € liegen.");
                }
            }
        }
    }

    ProductDto toDto(ProductEntity p) {
        return new ProductDto(p.getId(), p.getName(), p.getDescription(), p.getUnit(), p.getPriceGross(),
                p.getCategory(), p.getImagePath(), p.isActive(), p.getSortOrder(), parseOptions(p.getOptionsDefinition()));
    }

    private Options.Definition parseOptions(String json) {
        try {
            return mapper.readValue(json, Options.Definition.class);
        } catch (Exception e) {
            return Options.Definition.empty();
        }
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
