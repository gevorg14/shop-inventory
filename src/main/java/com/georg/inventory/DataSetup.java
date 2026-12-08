package com.georg.inventory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;

@Component
public class DataSetup implements ApplicationRunner {
    private final UserRepository users;
    private final ProductRepository products;
    private final UserService accounts;
    private final InventoryService inventory;
    @Value("${app.admin.username}") String username;
    @Value("${app.admin.password}") String password;
    @Value("${app.demo}") boolean demo;

    public DataSetup(UserRepository users, ProductRepository products, UserService accounts, InventoryService inventory) {
        this.users = users;
        this.products = products;
        this.accounts = accounts;
        this.inventory = inventory;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() == 0) {
            if (password == null || password.isBlank()) {
                throw new IllegalStateException("Set " + (demo ? "DEMO_PASSWORD" : "ADMIN_PASSWORD") + " before the first start.");
            }
            accounts.create(new Forms.UserForm(username, password, "ADMIN"));
            if (demo) accounts.create(new Forms.UserForm("staff", password, "STAFF"));
        }
        if (demo && products.count() == 0) {
            add("COF-001", "House blend coffee 250g", "Groceries", "475000000001", "4.20", "7.90", 10, 32);
            add("TEA-001", "Earl Grey tea", "Groceries", "475000000002", "2.10", "4.50", 8, 6);
            add("MIL-001", "Oat milk 1L", "Groceries", "475000000003", "1.20", "2.60", 12, 4);
            add("BOT-001", "Water bottle", "Home", "475000000004", "5.00", "12.00", 5, 18);
            add("BAG-001", "Cotton tote bag", "Accessories", "475000000005", "2.80", "8.00", 5, 24);
            add("CAN-001", "Scented candle", "Home", "475000000006", "3.40", "9.50", 4, 0);
            add("CHO-001", "Dark chocolate", "Groceries", "475000000007", "1.10", "2.90", 10, 45);
        }
    }

    private void add(String sku, String name, String category, String barcode, String cost, String price, int min, int stock) {
        Product p = inventory.saveProduct(null, new Forms.ProductForm(sku, name, category, barcode,
                new BigDecimal(cost), new BigDecimal(price), min));
        if (stock > 0) inventory.record(new Forms.MovementForm(p.id, Movement.Type.RECEIPT, stock, "Opening stock"), username);
    }
}
