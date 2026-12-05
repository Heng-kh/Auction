package com.ecommerce.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DashboardSummaryResponse {

    private long totalUsers;
    private long totalCustomers;
    private long totalCategories;
    private long totalProducts;
    private long activeProducts;
    private long totalOrders;
    private long pendingOrders;
    private BigDecimal totalRevenue = BigDecimal.ZERO;
    private BigDecimal completedPaymentsTotal = BigDecimal.ZERO;
    private long activeAuctions;
    private long scheduledAuctions;
    private long endedAuctions;
    private long pendingWinnerClaims;

    private List<String> revenueLabels = new ArrayList<>();
    private List<BigDecimal> revenueValues = new ArrayList<>();
    private List<String> statusLabels = new ArrayList<>();
    private List<Long> statusCounts = new ArrayList<>();

    private Map<String, Long> ordersByStatus = new LinkedHashMap<>();
    private List<OrderResponse> recentOrders = new ArrayList<>();
    private List<ProductResponse> lowStockProducts = new ArrayList<>();

    public DashboardSummaryResponse() {
    }

    public long getTotalUsers() {
        return totalUsers;
    }

    public void setTotalUsers(long totalUsers) {
        this.totalUsers = totalUsers;
    }

    public long getTotalCustomers() {
        return totalCustomers;
    }

    public void setTotalCustomers(long totalCustomers) {
        this.totalCustomers = totalCustomers;
    }

    public long getTotalCategories() {
        return totalCategories;
    }

    public void setTotalCategories(long totalCategories) {
        this.totalCategories = totalCategories;
    }

    public long getTotalProducts() {
        return totalProducts;
    }

    public void setTotalProducts(long totalProducts) {
        this.totalProducts = totalProducts;
    }

    public long getActiveProducts() {
        return activeProducts;
    }

    public void setActiveProducts(long activeProducts) {
        this.activeProducts = activeProducts;
    }

    public long getTotalOrders() {
        return totalOrders;
    }

    public void setTotalOrders(long totalOrders) {
        this.totalOrders = totalOrders;
    }

    public long getPendingOrders() {
        return pendingOrders;
    }

    public void setPendingOrders(long pendingOrders) {
        this.pendingOrders = pendingOrders;
    }

    public BigDecimal getTotalRevenue() {
        return totalRevenue;
    }

    public void setTotalRevenue(BigDecimal totalRevenue) {
        this.totalRevenue = totalRevenue;
    }

    public BigDecimal getCompletedPaymentsTotal() {
        return completedPaymentsTotal;
    }

    public void setCompletedPaymentsTotal(BigDecimal completedPaymentsTotal) {
        this.completedPaymentsTotal = completedPaymentsTotal;
    }

    public long getActiveAuctions() {
        return activeAuctions;
    }

    public void setActiveAuctions(long activeAuctions) {
        this.activeAuctions = activeAuctions;
    }

    public long getScheduledAuctions() {
        return scheduledAuctions;
    }

    public void setScheduledAuctions(long scheduledAuctions) {
        this.scheduledAuctions = scheduledAuctions;
    }

    public long getEndedAuctions() {
        return endedAuctions;
    }

    public void setEndedAuctions(long endedAuctions) {
        this.endedAuctions = endedAuctions;
    }

    public long getPendingWinnerClaims() {
        return pendingWinnerClaims;
    }

    public void setPendingWinnerClaims(long pendingWinnerClaims) {
        this.pendingWinnerClaims = pendingWinnerClaims;
    }

    public List<String> getRevenueLabels() {
        return revenueLabels;
    }

    public void setRevenueLabels(List<String> revenueLabels) {
        this.revenueLabels = revenueLabels;
    }

    public List<BigDecimal> getRevenueValues() {
        return revenueValues;
    }

    public void setRevenueValues(List<BigDecimal> revenueValues) {
        this.revenueValues = revenueValues;
    }

    public List<String> getStatusLabels() {
        return statusLabels;
    }

    public void setStatusLabels(List<String> statusLabels) {
        this.statusLabels = statusLabels;
    }

    public List<Long> getStatusCounts() {
        return statusCounts;
    }

    public void setStatusCounts(List<Long> statusCounts) {
        this.statusCounts = statusCounts;
    }

    public Map<String, Long> getOrdersByStatus() {
        return ordersByStatus;
    }

    public void setOrdersByStatus(Map<String, Long> ordersByStatus) {
        this.ordersByStatus = ordersByStatus;
    }

    public List<OrderResponse> getRecentOrders() {
        return recentOrders;
    }

    public void setRecentOrders(List<OrderResponse> recentOrders) {
        this.recentOrders = recentOrders;
    }

    public List<ProductResponse> getLowStockProducts() {
        return lowStockProducts;
    }

    public void setLowStockProducts(List<ProductResponse> lowStockProducts) {
        this.lowStockProducts = lowStockProducts;
    }
}
