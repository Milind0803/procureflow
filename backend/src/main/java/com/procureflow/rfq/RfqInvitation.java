package com.procureflow.rfq;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "rfq_invitations")
@Getter
@Setter
public class RfqInvitation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long rfqId;
    private Long supplierId;
    private Instant invitedAt = Instant.now();
}
