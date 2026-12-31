package com.shrunity.Itfirm.DTO.response;

import java.time.LocalDate;
import java.util.List;

/**
 * For admins. Cancelled and unpaid online orders are left out of everything.
 *
 * @param sales         what the orders of these days cost, with shipping and after coupons, in rupees
 * @param previousSales the same for as many days before them, up to the same time of day
 * @param refunds       what was, or is about to be, sent back for items that came back on these days, whenever ordered
 * @param days          every day, oldest first, in Indian time
 * @param toShip        orders to ship now, whenever they were placed. The fields after it are about now too
 */
public record DashboardResponse(long sales, long orders, long previousSales, long previousOrders, long refunds,
                                List<Day> days, List<BestSeller> bestSellers, long toShip, long returnsToHandle,
                                long lowStockProducts, List<LowStock> lowStock) {

    public record Day(LocalDate date, long sales, long orders) {
    }

    /** pieces doesn't count returned ones. inStore is false once the product is deleted. */
    public record BestSeller(Long productId, String name, String image, long pieces, boolean inStore) {
    }

    /** In how many of its sizes and colours a product is sold out, and in how many it nearly is. */
    public record LowStock(Long productId, String name, String image, long soldOut, long low) {
    }
}
