package com.ecommerce.service;

import com.ecommerce.dto.DashboardSummaryResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.ProductResponse;
import com.ecommerce.entity.AuctionStatus;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.WinnerStatus;
import com.ecommerce.repository.AuctionRepository;
import com.ecommerce.repository.AuctionWinnerRepository;
import com.ecommerce.repository.CategoryRepository;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private static final int LOW_STOCK_THRESHOLD = 10;
    private static final int REVENUE_CHART_DAYS = 7;

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final AuctionRepository auctionRepository;
    private final AuctionWinnerRepository auctionWinnerRepository;
    private final OrderService orderService;
    private final ProductService productService;

    public DashboardService(UserRepository userRepository,
                            CustomerRepository customerRepository,
                            CategoryRepository categoryRepository,
                            ProductRepository productRepository,
                            OrderRepository orderRepository,
                            PaymentRepository paymentRepository,
                            AuctionRepository auctionRepository,
                            AuctionWinnerRepository auctionWinnerRepository,
                            OrderService orderService,
                            ProductService productService) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.auctionRepository = auctionRepository;
        this.auctionWinnerRepository = auctionWinnerRepository;
        this.orderService = orderService;
        this.productService = productService;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary() {
        DashboardSummaryResponse summary = new DashboardSummaryResponse();

        summary.setTotalUsers(userRepository.count());
        summary.setTotalCustomers(customerRepository.count());
        summary.setTotalCategories(categoryRepository.count());
        summary.setTotalProducts(productRepository.count());
        summary.setActiveProducts(productRepository.countByStatusTrue());
        summary.setTotalOrders(orderRepository.count());
        summary.setPendingOrders(orderRepository.countByStatus(OrderStatus.PENDING));
        summary.setTotalRevenue(nonNullAmount(orderRepository.calculateTotalRevenue()));
        summary.setCompletedPaymentsTotal(nonNullAmount(paymentRepository.sumAmountByStatus(PaymentStatus.COMPLETED)));
        summary.setActiveAuctions(auctionRepository.countByStatus(AuctionStatus.ACTIVE));
        summary.setScheduledAuctions(auctionRepository.countByStatus(AuctionStatus.SCHEDULED));
        summary.setEndedAuctions(auctionRepository.countByStatus(AuctionStatus.ENDED));
        summary.setPendingWinnerClaims(auctionWinnerRepository.countByStatus(WinnerStatus.PENDING_PAYMENT));

        populateSevenDayRevenueChart(summary);
        populateOrderStatusBreakdown(summary);

        List<OrderResponse> recentOrders = orderRepository.findTop10ByOrderByCreatedAtDesc()
                .stream()
                .map(orderService::toResponse)
                .toList();
        summary.setRecentOrders(recentOrders);

        List<ProductResponse> lowStockProducts = productRepository
                .findByQuantityLessThanEqualAndStatusTrueOrderByQuantityAsc(LOW_STOCK_THRESHOLD)
                .stream()
                .map(productService::toResponse)
                .toList();
        summary.setLowStockProducts(lowStockProducts);

        return summary;
    }

    private void populateSevenDayRevenueChart(DashboardSummaryResponse summary) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(REVENUE_CHART_DAYS - 1L);
        LocalDateTime since = startDate.atStartOfDay();

        Map<LocalDate, BigDecimal> dailyRevenue = new LinkedHashMap<>();
        for (int i = 0; i < REVENUE_CHART_DAYS; i++) {
            dailyRevenue.put(startDate.plusDays(i), BigDecimal.ZERO);
        }

        List<Order> recentNonCancelledOrders = orderRepository
                .findByStatusNotAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(OrderStatus.CANCELLED, since);
        for (Order order : recentNonCancelledOrders) {
            if (order.getCreatedAt() == null || order.getTotalAmount() == null) {
                continue;
            }
            LocalDate orderDate = order.getCreatedAt().toLocalDate();
            if (dailyRevenue.containsKey(orderDate)) {
                dailyRevenue.computeIfPresent(orderDate, (date, current) -> current.add(order.getTotalAmount()));
            }
        }

        List<String> revenueLabels = new ArrayList<>(REVENUE_CHART_DAYS);
        List<BigDecimal> revenueValues = new ArrayList<>(REVENUE_CHART_DAYS);
        for (Map.Entry<LocalDate, BigDecimal> entry : dailyRevenue.entrySet()) {
            revenueLabels.add(entry.getKey().toString());
            revenueValues.add(entry.getValue());
        }
        summary.setRevenueLabels(revenueLabels);
        summary.setRevenueValues(revenueValues);
    }

    private void populateOrderStatusBreakdown(DashboardSummaryResponse summary) {
        Map<OrderStatus, Long> countsByStatus = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            countsByStatus.put(status, 0L);
        }

        for (Object[] row : orderRepository.countOrdersGroupedByStatus()) {
            if (row != null && row.length >= 2 && row[0] instanceof OrderStatus status && row[1] instanceof Number count) {
                countsByStatus.put(status, count.longValue());
            }
        }

        List<String> statusLabels = new ArrayList<>(OrderStatus.values().length);
        List<Long> statusCounts = new ArrayList<>(OrderStatus.values().length);
        Map<String, Long> ordersByStatus = new LinkedHashMap<>();

        for (OrderStatus status : OrderStatus.values()) {
            long count = countsByStatus.getOrDefault(status, 0L);
            statusLabels.add(status.name());
            statusCounts.add(count);
            ordersByStatus.put(status.name(), count);
        }

        summary.setStatusLabels(statusLabels);
        summary.setStatusCounts(statusCounts);
        summary.setOrdersByStatus(ordersByStatus);
    }

    private BigDecimal nonNullAmount(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
