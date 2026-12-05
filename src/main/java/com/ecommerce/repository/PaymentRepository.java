package com.ecommerce.repository;

import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @EntityGraph(attributePaths = {"order", "order.customer"})
    Optional<Payment> findWithOrderById(Long id);

    @EntityGraph(attributePaths = {"order", "order.customer"})
    List<Payment> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"order", "order.customer"})
    List<Payment> findByOrderIdOrderByCreatedAtDesc(Long orderId);

    @EntityGraph(attributePaths = {"order", "order.customer"})
    List<Payment> findByOrderCustomerIdOrderByCreatedAtDesc(Long customerId);

    @EntityGraph(attributePaths = {"order", "order.customer"})
    List<Payment> findByStatusOrderByCreatedAtDesc(PaymentStatus status);

    Optional<Payment> findByTransactionRef(String transactionRef);

    @Query("SELECT SUM(p.amount) FROM Payment p WHERE p.status = :status")
    Optional<BigDecimal> findRawAmountByStatus(@Param("status") PaymentStatus status);

    default BigDecimal sumAmountByStatus(PaymentStatus status) {
        return findRawAmountByStatus(status).orElse(BigDecimal.ZERO);
    }

    long countByStatus(PaymentStatus status);
}
