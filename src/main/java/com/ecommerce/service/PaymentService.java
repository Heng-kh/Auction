package com.ecommerce.service;

import com.ecommerce.dto.CreatePaymentRequest;
import com.ecommerce.dto.PaymentResponse;
import com.ecommerce.dto.UpdatePaymentStatusRequest;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;

    public PaymentService(PaymentRepository paymentRepository,
                          OrderRepository orderRepository,
                          CustomerRepository customerRepository) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getAllPayments() {
        return paymentRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsByUsername(String username) {
        return customerRepository.findByUserUsername(username)
                .map(customer -> paymentRepository.findByOrderCustomerIdOrderByCreatedAtDesc(customer.getId())
                        .stream()
                        .map(this::toResponse)
                        .toList())
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(Long id) {
        Payment payment = findPaymentWithOrderOrThrow(id);
        return toResponse(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentByIdForUser(Long id, String username, boolean isAdmin) {
        Payment payment = findPaymentWithOrderOrThrow(id);
        if (!isAdmin) {
            verifyOrderOwnership(payment.getOrder(), username);
        }
        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse createPayment(String username, boolean isAdmin, CreatePaymentRequest request) {
        if (request.getOrderId() == null) {
            throw new BadRequestException("Order ID is required.");
        }
        if (request.getPaymentMethod() == null) {
            throw new BadRequestException("Payment method is required.");
        }
        Order order = orderRepository.findWithDetailsById(request.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", request.getOrderId()));

        if (!isAdmin) {
            verifyOrderOwnership(order, username);
        }

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot create payment for a cancelled order.");
        }

        BigDecimal amount = request.getAmount() != null ? request.getAmount() : order.getTotalAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Payment amount must be greater than zero.");
        }

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setPaymentMethod(request.getPaymentMethod());
        payment.setAmount(amount);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTransactionRef(trimToNull(request.getTransactionRef()));

        Payment saved = paymentRepository.save(payment);
        return toResponse(saved);
    }

    @Transactional
    public PaymentResponse updatePaymentStatus(Long id, UpdatePaymentStatusRequest request) {
        if (request.getStatus() == null) {
            throw new BadRequestException("Payment status is required.");
        }

        Payment payment = findPaymentWithOrderOrThrow(id);
        payment.setStatus(request.getStatus());

        String ref = trimToNull(request.getTransactionRef());
        if (ref != null) {
            payment.setTransactionRef(ref);
        }

        if (request.getStatus() == PaymentStatus.COMPLETED) {
            if (payment.getPaidAt() == null) {
                payment.setPaidAt(LocalDateTime.now());
            }
            Order order = payment.getOrder();
            if (order != null && order.getStatus() == OrderStatus.PENDING) {
                order.setStatus(OrderStatus.CONFIRMED);
                orderRepository.save(order);
            }
        }

        Payment saved = paymentRepository.save(payment);
        return toResponse(saved);
    }

    public PaymentResponse toResponse(Payment payment) {
        PaymentResponse response = new PaymentResponse();
        response.setId(payment.getId());
        if (payment.getOrder() != null) {
            response.setOrderId(payment.getOrder().getId());
            response.setOrderNumber(payment.getOrder().getOrderNumber());
        }
        response.setPaymentMethod(payment.getPaymentMethod());
        response.setAmount(payment.getAmount());
        response.setStatus(payment.getStatus());
        response.setTransactionRef(payment.getTransactionRef());
        response.setPaidAt(payment.getPaidAt());
        response.setCreatedAt(payment.getCreatedAt());
        return response;
    }

    private Payment findPaymentWithOrderOrThrow(Long id) {
        return paymentRepository.findWithOrderById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "id", id));
    }

    private void verifyOrderOwnership(Order order, String username) {
        if (order == null
                || order.getCustomer() == null
                || order.getCustomer().getUser() == null
                || !order.getCustomer().getUser().getUsername().equals(username)) {
            throw new AccessDeniedException("You do not have permission to access payments for this order.");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
