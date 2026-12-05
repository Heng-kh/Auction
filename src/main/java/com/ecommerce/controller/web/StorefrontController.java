package com.ecommerce.controller.web;

import com.ecommerce.dto.AuctionResponse;
import com.ecommerce.dto.CategoryResponse;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.AuctionStatus;
import com.ecommerce.service.AuctionService;
import com.ecommerce.service.CategoryService;
import com.ecommerce.service.ProductService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * Renders the customer-facing storefront home/catalog and product detail pages.
 */
@Controller
public class StorefrontController {

    private final ProductService productService;
    private final CategoryService categoryService;
    private final AuctionService auctionService;

    public StorefrontController(
            ProductService productService,
            CategoryService categoryService,
            AuctionService auctionService
    ) {
        this.productService = productService;
        this.categoryService = categoryService;
        this.auctionService = auctionService;
    }

    @GetMapping({"/", "/shop"})
    public String shopHome(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            Model model
    ) {
        String trimmedKeyword = keyword != null && !keyword.isBlank() ? keyword.trim() : null;
        List<CategoryResponse> categories = categoryService.getActiveCategories();
        List<ProductResponse> products = productService.searchProducts(trimmedKeyword, categoryId, true);

        CategoryResponse selectedCategory = null;
        if (categoryId != null) {
            selectedCategory = categories.stream()
                    .filter(c -> categoryId.equals(c.getId()))
                    .findFirst()
                    .orElse(null);
        }

        List<AuctionResponse> liveAuctions = auctionService.getStorefrontAuctions().stream()
                .filter(a -> a.getStatus() == AuctionStatus.ACTIVE || a.getStatus() == AuctionStatus.SCHEDULED)
                .limit(4)
                .toList();

        model.addAttribute("categories", categories);
        model.addAttribute("products", products);
        model.addAttribute("keyword", trimmedKeyword != null ? trimmedKeyword : "");
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("selectedCategory", selectedCategory);
        model.addAttribute("liveAuctions", liveAuctions);
        return "shop/index";
    }

    @GetMapping({"/shop/products/{id}", "/products/{id}"})
    public String productDetail(@PathVariable Long id, Model model) {
        ProductResponse product = productService.getProductById(id);

        List<ProductResponse> relatedProducts = product.getCategoryId() != null
                ? productService.searchProducts(null, product.getCategoryId(), true).stream()
                        .filter(p -> !id.equals(p.getId()))
                        .limit(4)
                        .toList()
                : List.of();

        AuctionResponse relatedAuction = auctionService.getStorefrontAuctions().stream()
                .filter(a -> id.equals(a.getProductId())
                        && (a.getStatus() == AuctionStatus.ACTIVE || a.getStatus() == AuctionStatus.SCHEDULED))
                .findFirst()
                .orElse(null);

        model.addAttribute("product", product);
        model.addAttribute("relatedProducts", relatedProducts);
        model.addAttribute("relatedAuction", relatedAuction);
        return "shop/product-detail";
    }
}
