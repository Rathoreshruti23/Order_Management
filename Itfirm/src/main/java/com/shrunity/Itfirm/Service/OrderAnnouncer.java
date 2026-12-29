package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.Service.OrderEmails.News;
import com.shrunity.Itfirm.Service.OrderEmails.OrderChanged;
import com.shrunity.Itfirm.entity.CustomerOrder;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderAnnouncer {

    private final ApplicationEventPublisher events;

    /** Has the customer emailed once this change is saved, if they have confirmed their address. */
    public void announce(News news, CustomerOrder order) {
        if (order.getUser().isEmailConfirmed()) {
            events.publishEvent(new OrderChanged(news, order.getUser().getEmail(), OrderResponse.from(order)));
        }
    }
}
