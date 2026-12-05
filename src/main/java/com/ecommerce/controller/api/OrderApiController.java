package com.ecommerce.controller.api;

import com.ecommerce.dto.ApiResponse;
import com.ecommerce.dto.CreateOrderRequest;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.UpdateOrderStatusRequest;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for order retrieval, placement, and administrative status updates.
 */
@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Order creation, retrieval, and lifecycle management")
public class OrderApiController {

    private final OrderService orderService;

    public OrderApiController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @Operation(summary = "List orders (all orders for admins, own orders for customers)")
    public ResponseEntity<ApiResponse<List<OrderResponse>>> getOrders(
            @RequestParam(name = "status", required = false) OrderStatus status,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        boolean isAdmin = ApiAuthUtils.isAdmin(authentication);

        List<OrderResponse> orders;
        if (isAdmin) {
            orders = status != null ? orderService.getOrdersByStatus(status) : orderService.getAllOrders();
        } else {
            orders = orderService.getOrdersByUsername(username);
            if (status != null) {
                orders = orders.stream()
                        .filter(order -> order.getStatus() == status)
                        .toList();
            }
        }
        return ResponseEntity.ok(ApiResponse.ok(orders));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get order details by ID (enforces ownership for customers)")
    public ResponseEntity<ApiResponse<OrderResponse>> getOrderById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        boolean isAdmin = ApiAuthUtils.isAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.ok(orderService.getOrderByIdForUser(id, username, isAdmin)));
    }

    @PostMapping
    @Operation(summary = "Create a new order from the user's cart or explicit item list")
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        boolean isAdmin = ApiAuthUtils.isAdmin(authentication);
        OrderResponse created = orderService.createOrder(username, isAdmin, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Order created successfully", created));
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "Update order status (Admin)")
    public ResponseEntity<ApiResponse<OrderResponse>> updateOrderStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        OrderResponse updated = orderService.updateOrderStatus(id, request.getStatus());
        return ResponseEntity.ok(ApiResponse.ok("Order status updated successfully", updated));
    }
}
