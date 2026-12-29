package com.shrunity.Itfirm.Controller;

import com.shrunity.Itfirm.DTO.request.OrderStatusRequest;
import com.shrunity.Itfirm.DTO.request.ReturnStatusRequest;
import com.shrunity.Itfirm.DTO.response.AdminOrderResponse;
import com.shrunity.Itfirm.DTO.response.PageResponse;
import com.shrunity.Itfirm.Service.OrderService;
import com.shrunity.Itfirm.Service.ReturnService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Every customer's orders. SecurityConfig allows only admins on /api/admin/**. */
@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;
    private final ReturnService returnService;

    @GetMapping
    public PageResponse<AdminOrderResponse> list(@RequestParam(required = false) String status,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return orderService.listAll(status, page, size);
    }

    /** Returns somebody still has to act on. */
    @GetMapping("/returns")
    public PageResponse<AdminOrderResponse> openReturns(@RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return orderService.listOpenReturns(page, size);
    }

    @PutMapping("/{id}/return")
    public AdminOrderResponse updateReturn(@PathVariable Long id, @Valid @RequestBody ReturnStatusRequest request) {
        return returnService.updateStatus(id, request);
    }

    @PutMapping("/{id}/status")
    public AdminOrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody OrderStatusRequest request) {
        return orderService.updateStatus(id, request.status());
    }
}
