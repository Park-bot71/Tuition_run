package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.entity.DistributedLock;
import com.tuitionmanagement.app.repository.DistributedLockRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DistributedLockService {

    private final DistributedLockRepository lockRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    private final String instanceId = resolveInstanceId();

    public String getInstanceId() {
        return instanceId;
    }

    public boolean tryAcquire(String lockName, Duration leaseDuration) {
        return tryAcquire(lockName, instanceId, leaseDuration);
    }

    public boolean tryAcquire(String lockName, String owner, Duration leaseDuration) {
        Instant now = Instant.now(clock);
        Instant lockedUntil = now.plus(leaseDuration);

        try {
            Boolean updated = transactionTemplate.execute(status -> {
                int count = lockRepository.tryAcquireExisting(lockName, owner, now, lockedUntil);
                if (count > 0) {
                    return true;
                }
                if (!lockRepository.existsById(lockName)) {
                    DistributedLock lock = new DistributedLock();
                    lock.setLockName(lockName);
                    lock.setLockedBy(owner);
                    lock.setAcquiredAt(now);
                    lock.setLockedUntil(lockedUntil);
                    lockRepository.saveAndFlush(lock);
                    return true;
                }
                return false;
            });
            return Boolean.TRUE.equals(updated);
        } catch (DataIntegrityViolationException exception) {
            log.debug("Lost distributed lock race for lockName={}", lockName);
            return false;
        }
    }

    public void release(String lockName) {
        release(lockName, instanceId);
    }

    public void release(String lockName, String owner) {
        Instant now = Instant.now(clock);
        transactionTemplate.executeWithoutResult(status -> lockRepository.releaseLock(lockName, owner, now));
    }

    private String resolveInstanceId() {
        String hostname = System.getenv("HOSTNAME");
        if (hostname != null && !hostname.isBlank()) {
            return hostname.trim();
        }
        return "node-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
