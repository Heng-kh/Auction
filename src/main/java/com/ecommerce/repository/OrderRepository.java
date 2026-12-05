package com.ecommerce.repository;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);

    @EntityGraph(attributePaths = {"customer", "items", "items.product"})
    Optional<Order> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"customer", "items", "items.product"})
    Optional<Order> findWithDetailsByOrderNumber(String orderNumber);

    @EntityGraph(attributePaths = {"customer"})
    List<Order> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"customer"})
    Page<Order> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"customer"})
    List<Order> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    @EntityGraph(attributePaths = {"customer"})
    Page<Order> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"customer"})
    List<Order> findByStatusOrderByCreatedAtDesc(OrderStatus status);

    @EntityGraph(attributePaths = {"customer"})
    List<Order> findTop10ByOrderByCreatedAtDesc();

    List<Order> findByStatusNotAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(OrderStatus excludedStatus,
                                                                              LocalDateTime since);

    long countByStatus(OrderStatus status);

    long countByCustomerId(Long customerId);

    @Query("SELECT SUM(o.totalAmount) FROM Order o WHERE o.status <> :excludedStatus")
    Optional<BigDecimal> findRawTotalRevenueExcludingStatus(@Param("excludedStatus") OrderStatus excludedStatus);

    default BigDecimal sumTotalRevenueExcludingStatus(OrderStatus excludedStatus) {
        return findRawTotalRevenueExcludingStatus(excludedStatus).orElse(BigDecimal.ZERO);
    }

    @Query("SELECT SUM(o.totalAmount) FROM Order o WHERE o.status = :status")
    Optional<BigDecimal> findRawTotalRevenueByStatus(@Param("status") OrderStatus status);

    default BigDecimal sumTotalRevenueByStatus(OrderStatus status) {
        return findRawTotalRevenueByStatus(status).orElse(BigDecimal.ZERO);
    }

    @Query("SELECT SUM(o.totalAmount) FROM Order o WHERE o.status <> :excludedStatus AND o.createdAt >= :start AND o.createdAt < :end")
    Optional<BigDecimal> findRawRevenueBetween(@Param("excludedStatus") OrderStatus excludedStatus,
                                               @Param("start") LocalDateTime start,
                                               @Param("end") LocalDateTime end);

    default BigDecimal sumRevenueBetween(OrderStatus excludedStatus, LocalDateTime start, LocalDateTime end) {
        return findRawRevenueBetween(excludedStatus, start, end).orElse(BigDecimal.ZERO);
    }

    default BigDecimal calculateTotalRevenue() {
        return sumTotalRevenueExcludingStatus(OrderStatus.CANCELLED);
    }

    @Query("SELECT o.status, COUNT(o) FROM Order o GROUP BY o.status")
    List<Object[]> countOrdersGroupedByStatus();
}
