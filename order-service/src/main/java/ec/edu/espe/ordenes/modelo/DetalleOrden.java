package ec.edu.espe.ordenes.modelo;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/** Detalle con "foto" del producto (nombre, SKU, precio) tomada del servicio de productos al comprar. */
@Entity
@Table(name = "order_items",
        uniqueConstraints = @UniqueConstraint(name = "uq_order_items_product", columnNames = {"order_id", "product_id"}),
        check = {
                @CheckConstraint(name = "chk_order_items_quantity", constraint = "quantity BETWEEN 1 AND 100"),
                @CheckConstraint(name = "chk_order_items_subtotal", constraint = "subtotal = unit_price * quantity"),
                @CheckConstraint(name = "chk_order_items_price", constraint = "unit_price > 0 AND unit_price <= 1000000")
        })
@Getter
@Setter
@NoArgsConstructor
public class DetalleOrden {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, foreignKey = @ForeignKey(name = "fk_order_items_order"))
    private Orden orden;

    // UUID logico hacia products.id (otra BD): sin FK, se valida por API.
    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "product_name", nullable = false, length = 150)
    private String productName;

    @Column(name = "product_sku", nullable = false, length = 50)
    private String productSku;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "subtotal", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    public DetalleOrden(UUID productId, String nombre, String sku, BigDecimal precio, int cantidad) {
        this.productId = productId;
        this.productName = nombre;
        this.productSku = sku;
        this.unitPrice = precio.setScale(2, RoundingMode.HALF_UP);
        this.quantity = cantidad;
        this.subtotal = unitPrice.multiply(BigDecimal.valueOf(cantidad));
    }
}
