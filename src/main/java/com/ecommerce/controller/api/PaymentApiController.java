package com.ecommerce.controller.api;

import com.ecommerce.dto.ApiResponse;
import com.ecommerce.dto.CreatePaymentRequest;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.dto.UpdatePaymentStatusRequest;
import com.ecommerce.service.PaymentService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for recording and reconciling order payments.
 */
@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "Payment recording and status reconciliation")
public class PaymentApiController {

    private final PaymentService paymentService;

    public PaymentApiController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    @Operation(summary = "List payments (all payments for admins, own payments for customers)")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getPayments(Authentication authentication) {
        String username = ApiAuthUtils.requireUsername(authentication);
        List<PaymentResponse> payments = ApiAuthUtils.isAdmin(authentication)
                ? paymentService.getAllPayments()
                : paymentService.getPaymentsByUsername(username);
        return ResponseEntity.ok(ApiResponse.ok(payments));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get payment details by ID (enforces ownership for customers)")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPaymentById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        boolean isAdmin = ApiAuthUtils.isAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getPaymentByIdForUser(id, username, isAdmin)));
    }

    @PostMapping
    @Operation(summary = "Record a payment for an order")
    public ResponseEntity<ApiResponse<PaymentResponse>> createPayment(
            @Valid @RequestBody CreatePaymentRequest request,
            Authentication authentication
    ) {
        String username = ApiAuthUtils.requireUsername(authentication);
        boolean isAdmin = ApiAuthUtils.isAdmin(authentication);
        PaymentResponse created = paymentService.createPayment(username, isAdmin, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Payment recorded successfully", created));
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "Update payment status (Admin)")
    public ResponseEntity<ApiResponse<PaymentResponse>> updatePaymentStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdatePaymentStatusRequest request
    ) {
        PaymentResponse updated = paymentService.updatePaymentStatus(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Payment status updated successfully", updated));
    }
}
