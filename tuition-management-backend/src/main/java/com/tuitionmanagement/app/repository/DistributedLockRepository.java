package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.DistributedLock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface DistributedLockRepository extends JpaRepository<DistributedLock, String> {

    @Modifying
    @Query("""
            update DistributedLock l
            set l.lockedBy = :owner, l.lockedUntil = :lockedUntil, l.acquiredAt = :now
            where l.lockName = :lockName
              and (l.lockedUntil < :now or l.lockedBy = :owner)
            """)
    int tryAcquireExisting(
            @Param("lockName") String lockName,
            @Param("owner") String owner,
            @Param("now") Instant now,
            @Param("lockedUntil") Instant lockedUntil
    );

    @Modifying
    @Query("""
            update DistributedLock l
            set l.lockedUntil = :now
            where l.lockName = :lockName
              and l.lockedBy = :owner
            """)
    int releaseLock(
            @Param("lockName") String lockName,
            @Param("owner") String owner,
            @Param("now") Instant now
    );
}
