package com.dependencyx.backend.repository;

import com.dependencyx.backend.model.Project;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {

    /**
     * Fetch projects and their dependencies in one query so list rendering does not
     * trigger a count query per project (N+1).
     */
    @EntityGraph(attributePaths = "dependencies")
    List<Project> findAllByOrderByIdDesc();
}
