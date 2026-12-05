/**
 * admin-charts.js
 * Initializes Chart.js visualizations on /admin/dashboard.
 *
 * Expected global data contract:
 * window.DASHBOARD_DATA = {
 *   revenueLabels: ["2026-11-28", "2026-11-29", ...],
 *   revenueValues: [1250.00, 2499.50, ...],
 *   statusLabels: ["PENDING", "CONFIRMED", "SHIPPING", "DELIVERED", "CANCELLED"],
 *   statusCounts: [3, 5, 2, 12, 1]
 * };
 *
 * Expected canvas IDs:
 * - #revenueChart
 * - #orderStatusChart
 */
(function () {
    'use strict';

    window.__ADMIN_CHARTS__ = window.__ADMIN_CHARTS__ || {};

    const STATUS_COLORS = {
        PENDING: '#f59e0b',
        CONFIRMED: '#4f46e5',
        SHIPPING: '#0ea5e9',
        DELIVERED: '#10b981',
        CANCELLED: '#ef4444'
    };

    const FALLBACK_PALETTE = [
        '#4f46e5',
        '#10b981',
        '#0ea5e9',
        '#f59e0b',
        '#ef4444',
        '#8b5cf6',
        '#ec4899'
    ];

    function formatCurrency(val) {
        const num = Number(val);
        if (!Number.isFinite(num)) return '$0.00';
        try {
            return new Intl.NumberFormat('en-US', {
                style: 'currency',
                currency: 'USD',
                minimumFractionDigits: 2,
                maximumFractionDigits: 2
            }).format(num);
        } catch (e) {
            return '$' + num.toFixed(2);
        }
    }

    function destroyExisting(key) {
        if (window.__ADMIN_CHARTS__[key]) {
            try {
                window.__ADMIN_CHARTS__[key].destroy();
            } catch (e) {
                // ignore
            }
            delete window.__ADMIN_CHARTS__[key];
        }
    }

    function initRevenueChart(data) {
        const canvas = document.getElementById('revenueChart');
        if (!canvas || typeof window.Chart === 'undefined') return;

        destroyExisting('revenueChart');

        const labels = Array.isArray(data.revenueLabels) && data.revenueLabels.length
            ? data.revenueLabels
            : ['No Data'];
        const values = Array.isArray(data.revenueValues) && data.revenueValues.length
            ? data.revenueValues.map((v) => Number(v) || 0)
            : [0];

        const ctx = canvas.getContext('2d');
        const gradient = ctx.createLinearGradient(0, 0, 0, 300);
        gradient.addColorStop(0, 'rgba(79, 70, 229, 0.28)');
        gradient.addColorStop(1, 'rgba(79, 70, 229, 0.01)');

        window.__ADMIN_CHARTS__.revenueChart = new window.Chart(ctx, {
            type: 'line',
            data: {
                labels: labels,
                datasets: [
                    {
                        label: 'Revenue (USD)',
                        data: values,
                        borderColor: '#4f46e5',
                        backgroundColor: gradient,
                        borderWidth: 2.5,
                        fill: true,
                        tension: 0.35,
                        pointBackgroundColor: '#ffffff',
                        pointBorderColor: '#4f46e5',
                        pointBorderWidth: 2,
                        pointRadius: 4,
                        pointHoverRadius: 6
                    }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                interaction: {
                    mode: 'index',
                    intersect: false
                },
                plugins: {
                    legend: {
                        display: false
                    },
                    tooltip: {
                        backgroundColor: '#0f172a',
                        padding: 10,
                        cornerRadius: 8,
                        callbacks: {
                            label: function (context) {
                                return ' Revenue: ' + formatCurrency(context.parsed.y);
                            }
                        }
                    }
                },
                scales: {
                    x: {
                        grid: {
                            display: false
                        },
                        ticks: {
                            color: '#64748b',
                            font: { size: 12 }
                        }
                    },
                    y: {
                        beginAtZero: true,
                        grid: {
                            color: 'rgba(148, 163, 184, 0.18)',
                            drawBorder: false
                        },
                        ticks: {
                            color: '#64748b',
                            font: { size: 12 },
                            callback: function (value) {
                                return '$' + Number(value).toLocaleString('en-US');
                            }
                        }
                    }
                }
            }
        });
    }

    function initOrderStatusChart(data) {
        const canvas = document.getElementById('orderStatusChart');
        if (!canvas || typeof window.Chart === 'undefined') return;

        destroyExisting('orderStatusChart');

        const rawLabels = Array.isArray(data.statusLabels) ? data.statusLabels : [];
        const rawCounts = Array.isArray(data.statusCounts) ? data.statusCounts.map((c) => Number(c) || 0) : [];

        const total = rawCounts.reduce((acc, n) => acc + n, 0);
        const hasData = rawLabels.length > 0 && total > 0;

        const labels = hasData ? rawLabels : ['No Orders Yet'];
        const counts = hasData ? rawCounts : [1];
        const colors = hasData
            ? labels.map((lbl, idx) => {
                  const key = String(lbl).trim().toUpperCase();
                  return STATUS_COLORS[key] || FALLBACK_PALETTE[idx % FALLBACK_PALETTE.length];
              })
            : ['#cbd5e1'];

        const ctx = canvas.getContext('2d');
        window.__ADMIN_CHARTS__.orderStatusChart = new window.Chart(ctx, {
            type: 'doughnut',
            data: {
                labels: labels,
                datasets: [
                    {
                        data: counts,
                        backgroundColor: colors,
                        borderColor: '#ffffff',
                        borderWidth: 2,
                        hoverOffset: 6
                    }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                cutout: '66%',
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: {
                            usePointStyle: true,
                            pointStyle: 'circle',
                            padding: 16,
                            color: '#334155',
                            font: { size: 12, weight: '600' }
                        }
                    },
                    tooltip: {
                        backgroundColor: '#0f172a',
                        padding: 10,
                        cornerRadius: 8,
                        callbacks: {
                            label: function (context) {
                                if (!hasData) return ' No orders recorded yet';
                                const val = context.parsed || 0;
                                const pct = total > 0 ? ((val / total) * 100).toFixed(1) : '0.0';
                                return ` ${context.label}: ${val} (${pct}%)`;
                            }
                        }
                    }
                }
            }
        });
    }

    function initDashboardCharts() {
        const data = window.DASHBOARD_DATA || {};
        initRevenueChart(data);
        initOrderStatusChart(data);
    }

    document.addEventListener('DOMContentLoaded', initDashboardCharts);

    window.AdminCharts = {
        init: initDashboardCharts
    };
})();
