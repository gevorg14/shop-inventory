package com.georg.inventory;

import jakarta.validation.Validator;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class InventoryService {
    private final ProductRepository products;
    private final MovementRepository movements;
    private final Validator validator;

    public InventoryService(ProductRepository products, MovementRepository movements, Validator validator) {
        this.products = products;
        this.movements = movements;
        this.validator = validator;
    }

    public Product saveProduct(Long id, Forms.ProductForm form) {
        if (!validator.validate(form).isEmpty()) throw new IllegalArgumentException("Check the product fields.");
        Product p = id == null ? new Product() : locked(id);
        if (!p.active) throw new IllegalArgumentException("Archived products cannot be edited.");
        String sku = form.sku().toUpperCase(Locale.ROOT);
        String barcode = form.barcode() == null || form.barcode().isBlank() ? null : form.barcode();
        if (!sku.equals(p.sku) && products.existsBySku(sku)) {
            throw new IllegalArgumentException("This SKU already exists.");
        }
        if (barcode != null && !barcode.equals(p.barcode) && products.existsByBarcode(barcode)) {
            throw new IllegalArgumentException("This barcode already exists.");
        }
        p.sku = sku;
        p.name = form.name().strip();
        p.category = form.category().strip();
        p.barcode = barcode;
        p.purchasePrice = form.purchasePrice();
        p.salePrice = form.salePrice();
        p.minStock = form.minStock();
        return products.saveAndFlush(p);
    }

    public Movement record(Forms.MovementForm form, String username) {
        if (!validator.validate(form).isEmpty()) throw new IllegalArgumentException("Check the operation fields.");
        Product p = locked(form.productId());
        if (!p.active) throw new IllegalArgumentException("This product is archived.");
        String note = form.note() == null ? "" : form.note().strip();
        if ((form.type() == Movement.Type.WRITE_OFF || form.type() == Movement.Type.ADJUSTMENT) && note.isBlank()) {
            throw new IllegalArgumentException("Add a reason for a write-off or stock count.");
        }
        int delta;
        if (form.type() == Movement.Type.ADJUSTMENT) {
            delta = form.quantity() - p.quantity;
            if (delta == 0) throw new IllegalArgumentException("The counted quantity matches the current stock.");
        } else {
            if (form.quantity() == 0) throw new IllegalArgumentException("Quantity must be greater than zero.");
            delta = switch (form.type()) {
                case SALE, WRITE_OFF -> -form.quantity();
                default -> form.quantity();
            };
        }
        int after;
        try {
            after = Math.addExact(p.quantity, delta);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("The resulting stock is too large.");
        }
        if (after < 0) throw new IllegalArgumentException("Not enough stock. Available units: " + p.quantity + ".");
        p.quantity = after;
        Movement m = new Movement();
        m.product = p;
        m.sku = p.sku;
        m.productName = p.name;
        m.type = form.type();
        m.quantity = delta;
        m.balanceAfter = after;
        m.unitPrice = switch (form.type()) {
            case SALE, RETURN -> p.salePrice;
            default -> p.purchasePrice;
        };
        m.note = note;
        m.createdBy = username;
        m.createdAt = Instant.now();
        return movements.saveAndFlush(m);
    }

    public void archive(Long id) {
        Product p = locked(id);
        if (p.quantity != 0) throw new IllegalArgumentException("Only products with zero stock can be archived.");
        p.active = false;
    }

    public int importProducts(String csv) {
        List<List<String>> rows = Csv.read(csv);
        List<String> expected = List.of("sku", "name", "category", "barcode", "purchasePrice", "salePrice", "minStock");
        if (rows.isEmpty() || !rows.getFirst().equals(expected)) {
            throw new IllegalArgumentException("The CSV header must match the import template.");
        }
        if (rows.size() < 2) throw new IllegalArgumentException("The CSV has no products.");
        if (rows.size() > 2001) throw new IllegalArgumentException("Import up to 2,000 products at a time.");
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            try {
                if (row.size() != 7) throw new IllegalArgumentException("Expected 7 columns.");
                saveProduct(null, new Forms.ProductForm(row.get(0), row.get(1), row.get(2), row.get(3),
                        new BigDecimal(row.get(4)), new BigDecimal(row.get(5)), Integer.valueOf(row.get(6))));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Row " + (i + 1) + ": " + e.getMessage());
            }
        }
        return rows.size() - 1;
    }

    private Product locked(Long id) {
        return products.findLockedById(id).orElseThrow(() -> new IllegalArgumentException("Product not found."));
    }
}
