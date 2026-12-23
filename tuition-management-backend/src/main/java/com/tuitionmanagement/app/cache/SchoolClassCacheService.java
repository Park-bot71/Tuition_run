package com.tuitionmanagement.app.cache;

import com.tuitionmanagement.app.domain.entity.SchoolClass;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.SchoolClassRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SchoolClassCacheService {

    private final SchoolClassRepository schoolClassRepository;

    @Cacheable(cacheNames = CacheNames.SCHOOL_CLASSES, key = "#classLevel.name()")
    @Transactional(readOnly = true)
    public SchoolClassInfo getByClassLevel(ClassLevel classLevel) {
        SchoolClass entity = schoolClassRepository.findByClassLevel(classLevel)
                .orElseThrow(() -> new ResourceNotFoundException("School class not found: " + classLevel));
        return new SchoolClassInfo(entity.getId(), entity.getClassLevel(), entity.getDisplayName());
    }
}
