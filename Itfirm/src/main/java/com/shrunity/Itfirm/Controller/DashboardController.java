package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.response.DashboardResponse;
import com.shrunity.Itfirm.Service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** How the shop is doing. SecurityConfig allows only admins on /api/admin/**. */
@RestController
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    /** days: how many days to look at, today included. */
    @GetMapping("/api/admin/dashboard")
    public DashboardResponse get(@RequestParam(defaultValue = "30") int days) {
        return dashboardService.get(Math.max(1, Math.min(days, 366)));
    }
}
