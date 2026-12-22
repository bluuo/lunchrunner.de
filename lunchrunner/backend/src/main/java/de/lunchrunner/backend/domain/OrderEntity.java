package de.lunchrunner.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    private UUID id;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "customer_name", nullable = false)
    private String customerName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "items", nullable = false, columnDefinition = "jsonb")
    private String items;

    @Column(name = "total_price_gross", nullable = false)
    private BigDecimal totalGross;

    @Column(name = "currency_code", nullable = false)
    private String currencyCode = "EUR";

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    protected OrderEntity() {}

    public OrderEntity(UUID id, UUID deviceId, String customerName, String items, BigDecimal totalGross, LocalDate orderDate) {
        this.id = id;
        this.deviceId = deviceId;
        this.customerName = customerName;
        this.items = items;
        this.totalGross = totalGross;
        this.orderDate = orderDate;
    }

    public UUID getId() { return id; }
    public UUID getDeviceId() { return deviceId; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getItems() { return items; }
    public void setItems(String items) { this.items = items; }
    public BigDecimal getTotalGross() { return totalGross; }
    public void setTotalGross(BigDecimal totalGross) { this.totalGross = totalGross; }
    public String getCurrencyCode() { return currencyCode; }
    public LocalDate getOrderDate() { return orderDate; }
}
