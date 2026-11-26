package com.resolum.intiva.platform.communications.domain.model.aggregates;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "plan_push_receipts")
public class PlanPushReceipt {
    @Id
    private String id;
    private Instant processedAt;

    protected PlanPushReceipt() {}

    public PlanPushReceipt(String id) {
        this.id = id;
        this.processedAt = Instant.now();
    }
}
