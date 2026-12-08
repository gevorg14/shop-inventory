package com.georg.inventory;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Controller
public class InventoryController {
    private final ProductRepository products;
    private final MovementRepository movements;
    private final UserRepository users;
    private final InventoryService inventory;
    private final UserService accounts;
    @Value("${app.demo}") boolean demo;

    public InventoryController(ProductRepository products, MovementRepository movements, UserRepository users,
                               InventoryService inventory, UserService accounts) {
        this.products = products;
        this.movements = movements;
        this.users = users;
        this.inventory = inventory;
        this.accounts = accounts;
    }

    @ModelAttribute
    void shared(Model model, Authentication auth) {
        model.addAttribute("username", auth == null ? "" : auth.getName());
        model.addAttribute("isAdmin", auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
        model.addAttribute("demo", demo);
    }

    @GetMapping("/login")
    String login() { return "login"; }

    @GetMapping("/")
    String dashboard(Model model) {
        model.addAttribute("productCount", products.countByActiveTrue());
        model.addAttribute("units", products.totalUnits());
        model.addAttribute("value", products.stockValue());
        model.addAttribute("lowCount", products.countLowStock());
        model.addAttribute("lowProducts", products.lowStock(PageRequest.of(0, 6)));
        model.addAttribute("recent", movements.findTop8ByOrderByIdDesc());
        return "dashboard";
    }

    @GetMapping("/products")
    String products(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String category,
                    @RequestParam(defaultValue = "false") boolean low,
                    @RequestParam(defaultValue = "false") boolean archived,
                    @RequestParam(defaultValue = "0") int page, Model model) {
        q = q.strip();
        model.addAttribute("products", products.search(q, category, low, !archived,
                PageRequest.of(Math.clamp(page, 0, 1000000), 20, Sort.by("name").and(Sort.by("id")))));
        model.addAttribute("categories", products.categories());
        model.addAttribute("q", q);
        model.addAttribute("category", category);
        model.addAttribute("low", low);
        model.addAttribute("archived", archived);
        return "products";
    }

    @GetMapping("/products/new")
    String newProduct(Model model) {
        model.addAttribute("form", Forms.ProductForm.empty());
        return "product-form";
    }

    @GetMapping("/products/{id}/edit")
    String editProduct(@PathVariable Long id, Model model, RedirectAttributes flash) {
        Product p = products.findById(id).orElse(null);
        if (p == null || !p.active) {
            flash.addFlashAttribute("error", "Active product not found.");
            return "redirect:/products";
        }
        model.addAttribute("id", id);
        model.addAttribute("form", Forms.ProductForm.from(p));
        return "product-form";
    }

    @PostMapping("/products")
    String saveProduct(@RequestParam(required = false) Long id, @Valid @ModelAttribute("form") Forms.ProductForm form,
                       BindingResult result, Model model, RedirectAttributes flash) {
        model.addAttribute("id", id);
        if (result.hasErrors()) return "product-form";
        try {
            inventory.saveProduct(id, form);
        } catch (IllegalArgumentException | DataIntegrityViolationException e) {
            model.addAttribute("error", friendly(e));
            return "product-form";
        }
        flash.addFlashAttribute("success", id == null ? "Product added. Record a receipt to add stock." : "Product updated.");
        return "redirect:/products";
    }

    @PostMapping("/products/{id}/archive")
    String archive(@PathVariable Long id, RedirectAttributes flash) {
        try {
            inventory.archive(id);
            flash.addFlashAttribute("success", "Product archived. Its history is saved.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/products";
    }

    @GetMapping("/movements")
    String movements(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Movement.Type type,
                     @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("movements", movements.search(q.strip(), type,
                PageRequest.of(Math.clamp(page, 0, 1000000), 25, Sort.by("id").descending())));
        model.addAttribute("q", q);
        model.addAttribute("type", type);
        return "movements";
    }

    @GetMapping("/movements/new")
    String newMovement(@RequestParam(required = false) Long productId, Model model) {
        model.addAttribute("choices", products.findByActiveTrueOrderByNameAsc());
        model.addAttribute("form", new Forms.MovementForm(productId, Movement.Type.RECEIPT, 1, ""));
        return "movement-form";
    }

    @PostMapping("/movements")
    String record(@Valid @ModelAttribute("form") Forms.MovementForm form, BindingResult result,
                  Authentication auth, Model model, RedirectAttributes flash) {
        if (!result.hasErrors()) {
            try {
                inventory.record(form, auth.getName());
                flash.addFlashAttribute("success", "Operation recorded. Stock updated.");
                return "redirect:/movements";
            } catch (IllegalArgumentException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        model.addAttribute("choices", products.findByActiveTrueOrderByNameAsc());
        return "movement-form";
    }

    @GetMapping("/export/products.csv")
    ResponseEntity<byte[]> exportProducts() {
        StringBuilder csv = new StringBuilder("sku,name,category,barcode,purchasePrice,salePrice,minStock,quantity\r\n");
        for (Product p : products.findByActiveTrueOrderByNameAsc()) {
            csv.append(Csv.cell(p.sku)).append(',').append(Csv.cell(p.name)).append(',')
                    .append(Csv.cell(p.category)).append(',').append(Csv.cell(p.barcode)).append(',')
                    .append(p.purchasePrice).append(',').append(p.salePrice).append(',')
                    .append(p.minStock).append(',').append(p.quantity).append("\r\n");
        }
        return download("stock.csv", "\ufeff" + csv);
    }

    @GetMapping("/import/template.csv")
    ResponseEntity<byte[]> template() {
        return download("products-template.csv", "sku,name,category,barcode,purchasePrice,salePrice,minStock\r\n");
    }

    @GetMapping("/import")
    String importPage() { return "import"; }

    @PostMapping("/import")
    String importProducts(@RequestParam MultipartFile file, RedirectAttributes flash) throws IOException {
        try {
            if (file.isEmpty()) throw new IllegalArgumentException("Choose a CSV file.");
            int count = inventory.importProducts(new String(file.getBytes(), StandardCharsets.UTF_8));
            flash.addFlashAttribute("success", count + " products imported with zero stock. Add receipts separately.");
            return "redirect:/products";
        } catch (IllegalArgumentException | DataIntegrityViolationException e) {
            flash.addFlashAttribute("error", friendly(e));
            return "redirect:/import";
        }
    }

    @GetMapping("/users")
    String users(Model model) {
        model.addAttribute("users", users.findAllByOrderByUsernameAsc());
        return "users";
    }

    @PostMapping("/users")
    String createUser(@ModelAttribute Forms.UserForm form, RedirectAttributes flash) {
        try {
            accounts.create(form);
            flash.addFlashAttribute("success", "Account created.");
        } catch (IllegalArgumentException | DataIntegrityViolationException e) {
            flash.addFlashAttribute("error", friendly(e));
        }
        return "redirect:/users";
    }

    private String friendly(RuntimeException e) {
        return e instanceof DataIntegrityViolationException ? "This SKU, barcode or username already exists." : e.getMessage();
    }

    private ResponseEntity<byte[]> download(String name, String content) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}
