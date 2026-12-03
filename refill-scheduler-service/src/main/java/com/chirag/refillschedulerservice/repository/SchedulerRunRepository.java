package com.chirag.refillschedulerservice.repository;

import com.chirag.refillschedulerservice.entity.SchedulerRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SchedulerRunRepository extends JpaRepository<SchedulerRun, UUID> {

    List<SchedulerRun> findTop20ByOrderByRunStartedAtDesc();
}
