package com.ecommerce.controller.web;

import com.ecommerce.dto.CategoryRequest;
import com.ecommerce.dto.CategoryResponse;
import com.ecommerce.dto.ProductRequest;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.service.CategoryService;
import com.ecommerce.service.FileStorageService;
import com.ecommerce.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin")
public class AdminCatalogController {

    private final CategoryService categoryService;
    private final ProductService productService;
    private final FileStorageService fileStorageService;

    public AdminCatalogController(CategoryService categoryService,
                                  ProductService productService,
                                  FileStorageService fileStorageService) {
        this.categoryService = categoryService;
        this.productService = productService;
        this.fileStorageService = fileStorageService;
    }

    /* ==================== MODULE 3: CATEGORIES ==================== */

    @GetMapping("/categories")
    public String listCategories(Model model) {
        model.addAttribute("categories", categoryService.getAllCategories());
        return "admin/categories";
    }

    @GetMapping("/categories/new")
    public String newCategoryForm(Model model) {
        CategoryRequest request = new CategoryRequest();
        request.setStatus(Boolean.TRUE);
        model.addAttribute("categoryRequest", request);
        model.addAttribute("isEdit", false);
        return "admin/category-form";
    }

    @PostMapping("/categories")
    public String createCategory(@Valid @ModelAttribute("categoryRequest") CategoryRequest request,
                                 BindingResult bindingResult,
                                 @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("isEdit", false);
            return "admin/category-form";
        }
        try {
            if (imageFile != null && !imageFile.isEmpty()) {
                request.setImage(fileStorageService.storeFile(imageFile));
            }
            categoryService.createCategory(request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Category '" + request.getName().trim() + "' created successfully.");
            return "redirect:/admin/categories";
        } catch (ConflictException | BadRequestException ex) {
            model.addAttribute("isEdit", false);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/category-form";
        }
    }

    @GetMapping("/categories/{id}/edit")
    public String editCategoryForm(@PathVariable Long id, Model model) {
        CategoryResponse category = categoryService.getCategoryById(id);
        CategoryRequest request = new CategoryRequest();
        request.setName(category.getName());
        request.setDescription(category.getDescription());
        request.setImage(category.getImage());
        request.setStatus(category.getStatus() != null ? category.getStatus() : Boolean.TRUE);

        model.addAttribute("categoryId", id);
        model.addAttribute("categoryRequest", request);
        model.addAttribute("isEdit", true);
        return "admin/category-form";
    }

    @PostMapping({"/categories/{id}", "/categories/{id}/edit"})
    public String updateCategory(@PathVariable Long id,
                                 @Valid @ModelAttribute("categoryRequest") CategoryRequest request,
                                 BindingResult bindingResult,
                                 @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("categoryId", id);
            model.addAttribute("isEdit", true);
            return "admin/category-form";
        }
        try {
            if (imageFile != null && !imageFile.isEmpty()) {
                request.setImage(fileStorageService.storeFile(imageFile));
            }
            categoryService.updateCategory(id, request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Category '" + request.getName().trim() + "' updated successfully.");
            return "redirect:/admin/categories";
        } catch (ConflictException | BadRequestException | ResourceNotFoundException ex) {
            model.addAttribute("categoryId", id);
            model.addAttribute("isEdit", true);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/category-form";
        }
    }

    @PostMapping("/categories/{id}/delete")
    public String deleteCategory(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            categoryService.deleteCategory(id);
            redirectAttributes.addFlashAttribute("successMessage", "Category deleted successfully.");
        } catch (ConflictException | ResourceNotFoundException | BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/categories";
    }

    /* ==================== MODULE 4: PRODUCTS ==================== */

    @GetMapping("/products")
    public String listProducts(@RequestParam(value = "keyword", required = false) String keyword,
                               @RequestParam(value = "categoryId", required = false) Long categoryId,
                               Model model) {
        List<ProductResponse> products = productService.searchProducts(keyword, categoryId, false);
        model.addAttribute("products", products);
        model.addAttribute("categories", categoryService.getAllCategories());
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCategoryId", categoryId);
        return "admin/products";
    }

    @GetMapping("/products/new")
    public String newProductForm(Model model) {
        ProductRequest request = new ProductRequest();
        request.setQuantity(0);
        request.setStatus(Boolean.TRUE);
        model.addAttribute("productRequest", request);
        model.addAttribute("categories", categoryService.getAllCategories());
        model.addAttribute("isEdit", false);
        return "admin/product-form";
    }

    @PostMapping("/products")
    public String createProduct(@Valid @ModelAttribute("productRequest") ProductRequest request,
                                BindingResult bindingResult,
                                @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("categories", categoryService.getAllCategories());
            model.addAttribute("isEdit", false);
            return "admin/product-form";
        }
        try {
            if (imageFile != null && !imageFile.isEmpty()) {
                request.setImage(fileStorageService.storeFile(imageFile));
            }
            productService.createProduct(request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Product '" + request.getName().trim() + "' created successfully.");
            return "redirect:/admin/products";
        } catch (BadRequestException | ConflictException | ResourceNotFoundException ex) {
            model.addAttribute("categories", categoryService.getAllCategories());
            model.addAttribute("isEdit", false);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/product-form";
        }
    }

    @GetMapping("/products/{id}/edit")
    public String editProductForm(@PathVariable Long id, Model model) {
        ProductResponse product = productService.getProductById(id);
        ProductRequest request = new ProductRequest();
        request.setName(product.getName());
        request.setDescription(product.getDescription());
        request.setPrice(product.getPrice());
        request.setQuantity(product.getQuantity());
        request.setImage(product.getImage());
        request.setCategoryId(product.getCategoryId());
        request.setStatus(product.getStatus() != null ? product.getStatus() : Boolean.TRUE);

        model.addAttribute("productId", id);
        model.addAttribute("productRequest", request);
        model.addAttribute("categories", categoryService.getAllCategories());
        model.addAttribute("isEdit", true);
        return "admin/product-form";
    }

    @PostMapping({"/products/{id}", "/products/{id}/edit"})
    public String updateProduct(@PathVariable Long id,
                                @Valid @ModelAttribute("productRequest") ProductRequest request,
                                BindingResult bindingResult,
                                @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("productId", id);
            model.addAttribute("categories", categoryService.getAllCategories());
            model.addAttribute("isEdit", true);
            return "admin/product-form";
        }
        try {
            if (imageFile != null && !imageFile.isEmpty()) {
                request.setImage(fileStorageService.storeFile(imageFile));
            }
            productService.updateProduct(id, request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Product '" + request.getName().trim() + "' updated successfully.");
            return "redirect:/admin/products";
        } catch (BadRequestException | ConflictException | ResourceNotFoundException ex) {
            model.addAttribute("productId", id);
            model.addAttribute("categories", categoryService.getAllCategories());
            model.addAttribute("isEdit", true);
            model.addAttribute("errorMessage", ex.getMessage());
            return "admin/product-form";
        }
    }

    @PostMapping("/products/{id}/delete")
    public String deleteProduct(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            productService.deleteProduct(id);
            redirectAttributes.addFlashAttribute("successMessage", "Product deleted successfully.");
        } catch (ConflictException | ResourceNotFoundException | BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products";
    }
}
