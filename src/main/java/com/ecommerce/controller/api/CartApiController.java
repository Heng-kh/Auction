package com.ecommerce.controller.api;

import com.ecommerce.dto.AddToCartRequest;
import com.ecommerce.dto.ApiResponse;
import com.ecommerce.dto.CartResponse;
import com.ecommerce.dto.UpdateCartItemRequest;
import com.ecommerce.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for managing the authenticated user's shopping cart.
 */
@RestController
@RequestMapping("/api/cart")
@Tag(name = "Shopping Cart", description = "Authenticated user shopping cart operations")
public class CartApiController {

    private final CartService cartService;

    public CartApiController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    @Operation(summary = "Get the current user's shopping cart")
    public ResponseEntity<ApiResponse<CartResponse>> getCart(Authentication authentication) {
        String username = ApiAuthUtils.requireUsername(authentication);
        return ResponseEntity.ok(ApiResponse.ok(cartService.getCartByUsername(username)));
    }

    @PostMapping("/items")
    @Operation(summary = "Add a product item to the current user's cart")
    public ResponseEntity<ApiResponse<CartResponse>> addItem(
            @Valid @RequestBody AddToCartRequest request,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        CartResponse updated = cartService.addItemToCart(username, request);
        return ResponseEntity.ok(ApiResponse.ok("Item added to cart", updated));
    }

    @PutMapping("/items/{itemId}")
    @Operation(summary = "Update the quantity of an item in the current user's cart")
    public ResponseEntity<ApiResponse<CartResponse>> updateItem(
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateCartItemRequest request,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        CartResponse updated = cartService.updateCartItem(username, itemId, request);
        return ResponseEntity.ok(ApiResponse.ok("Cart item updated", updated));
    }

    @DeleteMapping("/items/{itemId}")
    @Operation(summary = "Remove a specific item from the current user's cart")
    public ResponseEntity<ApiResponse<CartResponse>> removeItem(
            @PathVariable Long itemId,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        CartResponse updated = cartService.removeCartItem(username, itemId);
        return ResponseEntity.ok(ApiResponse.ok("Item removed from cart", updated));
    }

    @DeleteMapping
    @Operation(summary = "Clear all items from the current user's cart")
    public ResponseEntity<ApiResponse<CartResponse>> clearCart(Authentication authentication) {
        String username = ApiAuthUtils.requireUsername(authentication);
        CartResponse cleared = cartService.clearCart(username);
        return ResponseEntity.ok(ApiResponse.ok("Cart cleared", cleared));
    }
}
