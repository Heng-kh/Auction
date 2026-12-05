package com.ecommerce.controller.web;

import com.ecommerce.dto.CartResponse;
import com.ecommerce.dto.CategoryResponse;
import com.ecommerce.dto.CustomerResponse;
import com.ecommerce.entity.Role;
import com.ecommerce.service.CartService;
import com.ecommerce.service.CategoryService;
import com.ecommerce.service.CustomerService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

/**
 * Provides shared storefront model attributes (active categories, cart item count,
 * and current request path) to all MVC web controllers.
 */
@ControllerAdvice(basePackages = "com.ecommerce.controller.web")
public class GlobalModelAdvice {

    private final CategoryService categoryService;
    private final CartService cartService;

    public GlobalModelAdvice(CategoryService categoryService, CartService cartService) {
        this.categoryService = categoryService;
        this.cartService = cartService;
    }

    @ModelAttribute("activeCategories")
    public List<CategoryResponse> activeCategories() {
        try {
            return categoryService.getActiveCategories();
        } catch (Exception ex) {
            return List.of();
        }
    }

    @ModelAttribute("cartItemCount")
    public int cartItemCount(Authentication authentication, HttpServletRequest request) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return 0;
        }
        String path = request != null ? request.getRequestURI() : null;
        if (path != null && (path.equals("/admin") || path.startsWith("/admin/"))) {
            return 0;
        }
        if (isAdmin(authentication)) {
            return 0;
        }
        try {
            CartResponse cart = cartService.getCartByUsername(authentication.getName());
            return cart != null ? cart.getTotalItems() : 0;
        } catch (Exception ex) {
            return 0;
        }
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request != null && request.getRequestURI() != null ? request.getRequestURI() : "";
    }

    static boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> Role.ROLE_ADMIN.name().equals(authority.getAuthority()));
    }

    static CustomerResponse findCustomerSafely(CustomerService customerService, String username) {
        try {
            return customerService.getCustomerByUsername(username);
        } catch (Exception ex) {
            return null;
        }
    }

    static String buildDefaultAddress(CustomerResponse customer) {
        if (customer == null || customer.getAddress() == null || customer.getAddress().isBlank()) {
            return "";
        }
        String address = customer.getAddress().trim();
        if (customer.getCity() != null && !customer.getCity().isBlank()) {
            return address + ", " + customer.getCity().trim();
        }
        return address;
    }
}
