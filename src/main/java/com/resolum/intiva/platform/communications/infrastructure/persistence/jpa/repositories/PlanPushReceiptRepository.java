package com.resolum.intiva.platform.communications.infrastructure.persistence.jpa.repositories;

import com.resolum.intiva.platform.communications.domain.model.aggregates.PlanPushReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanPushReceiptRepository extends JpaRepository<PlanPushReceipt, String> {}
