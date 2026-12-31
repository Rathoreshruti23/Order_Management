package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.response.DashboardResponse;
import com.shrunity.Itfirm.DTO.response.DashboardResponse.BestSeller;
import com.shrunity.Itfirm.DTO.response.DashboardResponse.Day;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Repository.OrderRepository.Sale;
import com.shrunity.Itfirm.Repository.OrderRepository.SoldProduct;
import com.shrunity.Itfirm.Repository.ProductRepository;
import com.shrunity.Itfirm.Repository.ProductStockRepository;
import com.shrunity.Itfirm.entity.OrderReturn;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.Product;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final List<String> SOLD = List.of(OrderStatus.PLACED, OrderStatus.SHIPPED, OrderStatus.DELIVERED);
    /** The items are back, so the money goes back too. */
    private static final List<String> RETURNED = List.of(OrderReturn.REFUND_DUE, OrderReturn.REFUNDED);
    private static final int LOW_STOCK = 5; // like shrunity-store/src/utils/stock.js
    private static final int BEST_SELLERS = 5;
    private static final int LOW_STOCK_SHOWN = 5;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final ProductStockRepository stockRepository;

    public DashboardResponse get(int days) {
        Instant now = Instant.now();
        LocalDate today = LocalDate.ofInstant(now, INDIA);
        LocalDate first = today.minusDays(days - 1);
        Instant start = first.atStartOfDay(INDIA).toInstant();
        Duration length = Duration.ofDays(days);

        // Today isn't over, so the days before are counted up to the same time of day
        List<Sale> before = orderRepository.findSales(SOLD, start.minus(length), now.minus(length));
        List<Sale> sales = orderRepository.findSales(SOLD, start, now);
        Map<LocalDate, List<Sale>> byDay = sales.stream()
                .collect(Collectors.groupingBy(s -> LocalDate.ofInstant(s.createdAt(), INDIA)));
        return new DashboardResponse(total(sales), sales.size(), total(before), before.size(),
                sales.stream().filter(s -> RETURNED.contains(String.valueOf(s.returnStatus()))).mapToLong(Sale::refund).sum(),
                first.datesUntil(today.plusDays(1)).map(d -> {
                    List<Sale> ofDay = byDay.getOrDefault(d, List.of());
                    return new Day(d, total(ofDay), ofDay.size());
                }).toList(),
                bestSellers(start, now),
                orderRepository.countByStatus(OrderStatus.PLACED),
                orderRepository.countByOrderReturnStatusIn(OrderReturn.OPEN),
                stockRepository.countLowProducts(LOW_STOCK),
                stockRepository.findLow(LOW_STOCK, Limit.of(LOW_STOCK_SHOWN)));
    }

    private static long total(List<Sale> sales) {
        return sales.stream().mapToLong(Sale::total).sum();
    }

    private List<BestSeller> bestSellers(Instant from, Instant to) {
        List<SoldProduct> sold = orderRepository.findBestSellers(SOLD, RETURNED, from, to, Limit.of(BEST_SELLERS));
        Map<Long, Product> products = productRepository
                .findByIdInAndCategoryIsNotNull(sold.stream().map(SoldProduct::productId).toList()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        return sold.stream().map(s -> {
            Product p = products.get(s.productId());
            return p == null ? new BestSeller(s.productId(), s.name(), s.image(), s.pieces(), false)
                    : new BestSeller(p.getId(), p.getProductName(), p.getImage(), s.pieces(), true);
        }).toList();
    }
}
