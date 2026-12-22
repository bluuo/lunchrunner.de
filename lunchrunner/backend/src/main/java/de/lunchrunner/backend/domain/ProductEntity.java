package de.lunchrunner.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "products")
public class ProductEntity {

    @Id
    private UUID id;

    @Column(name = "product_name", nullable = false)
    private String name;

    @Column(name = "product_description")
    private String description;

    @Column(name = "product_price_gross", nullable = false)
    private BigDecimal priceGross;

    @Column(name = "currency_code", nullable = false)
    private String currencyCode = "EUR";

    @Column(name = "product_category")
    private String category;

    @Column(name = "product_active", nullable = false)
    private boolean active = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "options_definition", nullable = false, columnDefinition = "jsonb")
    private String optionsDefinition = "{\"groups\":[]}";

    @Column(name = "image_path")
    private String imagePath;

    @Column(name = "unit", nullable = false)
    private String unit = "Stück";

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected ProductEntity() {}

    public ProductEntity(UUID id) {
        this.id = id;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getPriceGross() { return priceGross; }
    public void setPriceGross(BigDecimal priceGross) { this.priceGross = priceGross; }
    public String getCurrencyCode() { return currencyCode; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public String getOptionsDefinition() { return optionsDefinition; }
    public void setOptionsDefinition(String optionsDefinition) { this.optionsDefinition = optionsDefinition; }
    public String getImagePath() { return imagePath; }
    public void setImagePath(String imagePath) { this.imagePath = imagePath; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
