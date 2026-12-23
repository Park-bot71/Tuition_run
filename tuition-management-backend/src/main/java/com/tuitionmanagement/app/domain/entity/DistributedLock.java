package com.tuitionmanagement.app.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "distributed_locks")
public class DistributedLock {

    @Id
    @Column(name = "lock_name", nullable = false, length = 100)
    private String lockName;

    @Column(name = "locked_by", nullable = false, length = 120)
    private String lockedBy;

    @Column(name = "locked_until", nullable = false)
    private Instant lockedUntil;

    @Column(name = "acquired_at", nullable = false)
    private Instant acquiredAt;
}
