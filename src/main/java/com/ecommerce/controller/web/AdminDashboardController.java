package com.ecommerce.controller.web;

import com.ecommerce.dto.DashboardSummaryResponse;
import com.ecommerce.service.DashboardService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin")
public class AdminDashboardController {

    private final DashboardService dashboardService;

    public AdminDashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping({"", "/", "/dashboard"})
    public String dashboard(Model model) {
        DashboardSummaryResponse summary = dashboardService.getSummary();
        model.addAttribute("summary", summary);
        return "admin/dashboard";
    }
}
