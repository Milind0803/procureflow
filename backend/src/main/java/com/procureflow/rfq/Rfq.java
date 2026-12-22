package com.procureflow.rfq;

import com.procureflow.common.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "rfqs")
@Getter
@Setter
public class Rfq extends BaseEntity {
    public enum Status { DRAFT, PUBLISHED, CLOSED, AWARDED }

    private String title;
    private String description;
    private BigDecimal budget;
    private Instant deadline;

    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;

    private Long createdBy;

    @OneToMany(mappedBy = "rfq", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<RfqItem> items = new ArrayList<>();

    /** Submissions are over once the RFQ is closed or its deadline has passed. */
    public boolean biddingClosed() {
        return status == Status.CLOSED || status == Status.AWARDED
                || (status == Status.PUBLISHED && deadline.isBefore(Instant.now()));
    }

    public boolean acceptingQuotes() {
        return status == Status.PUBLISHED && deadline.isAfter(Instant.now());
    }
}
