package com.georg.inventory;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.*;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "app.admin.password=testing12345!", "app.demo=false"
})
@AutoConfigureMockMvc
@WithMockUser(username = "admin", roles = "ADMIN")
class InventoryTest {
    @Autowired InventoryService inventory;
    @Autowired ProductRepository products;
    @Autowired MovementRepository movements;
    @Autowired UserRepository users;
    @Autowired UserService accounts;
    @Autowired PasswordEncoder encoder;
    @Autowired MockMvc mvc;

    @BeforeEach
    void clearStock() {
        movements.deleteAllInBatch();
        products.deleteAllInBatch();
    }

    Product product(String sku) {
        return inventory.saveProduct(null, new Forms.ProductForm(sku, "Coffee", "Groceries", "",
                new BigDecimal("3.20"), new BigDecimal("6.50"), 5));
    }

    void record(Product p, Movement.Type type, int quantity, String note) {
        inventory.record(new Forms.MovementForm(p.id, type, quantity, note), "admin");
    }

    @Test
    void receiptSaleReturnAndWriteOffHaveCorrectBalances() {
        Product p = product("COF");
        record(p, Movement.Type.RECEIPT, 10, "Supplier");
        record(p, Movement.Type.SALE, 3, "");
        record(p, Movement.Type.RETURN, 1, "Customer return");
        record(p, Movement.Type.WRITE_OFF, 2, "Damaged");
        assertThat(products.findById(p.id).orElseThrow().quantity).isEqualTo(6);
        assertThat(movements.findTop8ByOrderByIdDesc()).extracting(Movement::getBalanceAfter).containsExactly(6, 8, 7, 10);
        assertThat(movements.findTop8ByOrderByIdDesc().getFirst().createdBy).isEqualTo("admin");
    }

    @Test
    void oversellingDoesNotChangeStockOrHistory() {
        Product p = product("COF");
        record(p, Movement.Type.RECEIPT, 2, "");
        assertThatThrownBy(() -> record(p, Movement.Type.SALE, 3, "")).isInstanceOf(IllegalArgumentException.class);
        assertThat(products.findById(p.id).orElseThrow().quantity).isEqualTo(2);
        assertThat(movements.count()).isEqualTo(1);
    }

    @Test
    void concurrentSalesCannotOversell() throws Exception {
        Product p = product("COF");
        record(p, Movement.Type.RECEIPT, 3, "");
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> sale = () -> {
                start.await();
                try { record(p, Movement.Type.SALE, 2, ""); return true; }
                catch (IllegalArgumentException e) { return false; }
            };
            Future<Boolean> first = pool.submit(sale);
            Future<Boolean> second = pool.submit(sale);
            start.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS) ^ second.get(10, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(products.findById(p.id).orElseThrow().quantity).isEqualTo(1);
        assertThat(movements.count()).isEqualTo(2);
    }

    @Test
    void stockCountUsesActualQuantityAndAllowsZero() {
        Product p = product("COF");
        record(p, Movement.Type.RECEIPT, 10, "");
        record(p, Movement.Type.ADJUSTMENT, 7, "Shelf count");
        Movement count = movements.findTop8ByOrderByIdDesc().getFirst();
        assertThat(count.quantity).isEqualTo(-3);
        assertThat(count.balanceAfter).isEqualTo(7);
        record(p, Movement.Type.ADJUSTMENT, 0, "Empty shelf");
        assertThat(products.findById(p.id).orElseThrow().quantity).isZero();
    }

    @Test
    void reasonAndPositiveOperationQuantityAreRequired() {
        Product p = product("COF");
        assertThatThrownBy(() -> record(p, Movement.Type.RECEIPT, 0, "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record(p, Movement.Type.ADJUSTMENT, 2, "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record(p, Movement.Type.WRITE_OFF, 1, "")).isInstanceOf(IllegalArgumentException.class);
        assertThat(movements.count()).isZero();
    }

    @Test
    void archivingRequiresZeroStockAndKeepsHistory() {
        Product p = product("COF");
        record(p, Movement.Type.RECEIPT, 2, "");
        assertThatThrownBy(() -> inventory.archive(p.id)).isInstanceOf(IllegalArgumentException.class);
        record(p, Movement.Type.WRITE_OFF, 2, "Expired");
        inventory.archive(p.id);
        assertThat(products.findById(p.id).orElseThrow().active).isFalse();
        assertThat(movements.count()).isEqualTo(2);
        assertThatThrownBy(() -> record(p, Movement.Type.RECEIPT, 1, "")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void productEditsKeepStockAndHistoricalPrices() {
        Product p = product("COF");
        record(p, Movement.Type.RECEIPT, 5, "");
        inventory.saveProduct(p.id, new Forms.ProductForm("COF", "New name", "Home", "",
                BigDecimal.TEN, BigDecimal.TEN, 1));
        assertThat(products.findById(p.id).orElseThrow().quantity).isEqualTo(5);
        Movement old = movements.findTop8ByOrderByIdDesc().getFirst();
        assertThat(old.productName).isEqualTo("Coffee");
        assertThat(old.unitPrice).isEqualByComparingTo("3.20");
    }

    @Test
    void failedImportRollsBackAllRows() {
        String header = "sku,name,category,barcode,purchasePrice,salePrice,minStock\n";
        assertThatThrownBy(() -> inventory.importProducts(header + "NEW,Coffee,Food,,1.20,2.50,5\nNEW,Tea,Food,,1,2,3\n"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Row 3");
        assertThat(products.count()).isZero();
        assertThatThrownBy(() -> inventory.importProducts(header + "BAD,Coffee,Food,,-1,2,5\n"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(products.count()).isZero();
    }

    @Test
    void quotedCsvImportsAndExportEscapesFormulaCells() {
        int count = inventory.importProducts("\ufeffsku,name,category,barcode,purchasePrice,salePrice,minStock\r\nCOF,\"Coffee, dark\",Food,,1.20,2.50,5\r\n");
        assertThat(count).isEqualTo(1);
        assertThat(products.findBySku("COF").orElseThrow().name).isEqualTo("Coffee, dark");
        assertThat(Csv.cell("=1+1")).isEqualTo("\"'=1+1\"");
        assertThatThrownBy(() -> Csv.read("\"unclosed")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotManageCatalogueOrAccounts() throws Exception {
        mvc.perform(get("/products/new")).andExpect(status().isForbidden());
        mvc.perform(get("/users")).andExpect(status().isForbidden());
        mvc.perform(post("/users").with(csrf()).param("username", "bad").param("password", "testing12345!").param("role", "ADMIN"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/products").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/import").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/products")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "worker", roles = "STAFF")
    void staffCanRecordOperationsAndActorComesFromSession() throws Exception {
        Product p = product("COF");
        mvc.perform(post("/movements").with(csrf()).param("productId", p.id.toString())
                .param("type", "RECEIPT").param("quantity", "3").param("note", "Delivery").param("createdBy", "admin"))
                .andExpect(status().is3xxRedirection());
        assertThat(movements.findTop8ByOrderByIdDesc().getFirst().createdBy).isEqualTo("worker");
    }

    @Test
    void postsRequireCsrfAndStockCannotBeSetThroughProductForm() throws Exception {
        mvc.perform(post("/movements")).andExpect(status().isForbidden());
        mvc.perform(post("/products").with(csrf()).param("sku", "COF").param("name", "Coffee")
                .param("category", "Food").param("barcode", "").param("purchasePrice", "1.20")
                .param("salePrice", "2.50").param("minStock", "5").param("quantity", "999"))
                .andExpect(status().is3xxRedirection());
        assertThat(products.findBySku("COF").orElseThrow().quantity).isZero();
    }

    @Test
    @WithAnonymousUser
    void anonymousUsersAreSentToLogin() throws Exception {
        mvc.perform(get("/products")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(status().isOk());
    }

    @Test
    void pagesRenderAndPasswordsAreHashed() throws Exception {
        Product p = product("COF");
        record(p, Movement.Type.RECEIPT, 3, "Delivery");
        for (String page : new String[]{"/", "/products", "/products/new", "/products/" + p.id + "/edit",
                "/movements", "/movements/new?productId=" + p.id, "/import", "/users"}) {
            mvc.perform(get(page)).andExpect(status().isOk());
        }
        mvc.perform(get("/export/products.csv")).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"stock.csv\""));
        AppUser admin = users.findByUsername("admin").orElseThrow();
        assertThat(admin.password).isNotEqualTo("testing12345!");
        assertThat(encoder.matches("testing12345!", admin.password)).isTrue();
        assertThatThrownBy(() -> accounts.create(new Forms.UserForm("newuser", "testing12345!", "ROOT")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void demoAccountsUseTheConfiguredPassword() {
        UserRepository demoUsers = mock(UserRepository.class);
        ProductRepository demoProducts = mock(ProductRepository.class);
        UserService demoAccounts = mock(UserService.class);
        when(demoUsers.count()).thenReturn(0L);
        when(demoProducts.count()).thenReturn(1L);
        DataSetup setup = new DataSetup(demoUsers, demoProducts, demoAccounts, mock(InventoryService.class));
        setup.demo = true;
        setup.username = "admin";
        setup.password = "x".repeat(12);
        setup.run(null);
        verify(demoAccounts).create(new Forms.UserForm("admin", setup.password, "ADMIN"));
        verify(demoAccounts).create(new Forms.UserForm("staff", setup.password, "STAFF"));
        setup.password = "";
        assertThatThrownBy(() -> setup.run(null)).isInstanceOf(IllegalStateException.class).hasMessageContaining("DEMO_PASSWORD");
        setup.demo = false;
        assertThatThrownBy(() -> setup.run(null)).isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_PASSWORD");
    }
}
