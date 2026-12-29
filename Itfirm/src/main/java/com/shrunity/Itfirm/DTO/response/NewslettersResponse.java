package com.shrunity.Itfirm.DTO.response;

import com.shrunity.Itfirm.entity.Newsletter;

import java.time.Instant;
import java.util.List;

/** For admins. available is false while emails are off. */
public record NewslettersResponse(long subscribers, boolean available, List<Item> newsletters) {

    /** finishedAt is null while it is being sent. failed is how many people may not have got it. */
    public record Item(Long id, String subject, String text, Instant createdAt, Instant finishedAt, int sent, int failed) {

        public static Item from(Newsletter n) {
            return new Item(n.getId(), n.getSubject(), n.getText(), n.getCreatedAt(), n.getFinishedAt(), n.getSent(),
                    n.getFailed());
        }
    }
}
