package com.dependencyx.backend.repository;

import com.dependencyx.backend.model.Dependency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DependencyRepository extends JpaRepository<Dependency, Long> {

    List<Dependency> findByProjectId(Long projectId);

    long countByProjectId(Long projectId);

    long countByProjectIdAndOutdatedTrue(Long projectId);
}
