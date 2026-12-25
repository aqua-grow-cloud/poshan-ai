package com.poshanai.ordering.internal;

import com.poshanai.ordering.ProblemStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface MealProblemRepository extends Repository<MealProblem, UUID> {

    MealProblem save(MealProblem problem);

    Optional<MealProblem> findById(UUID id);

    boolean existsByCustomerMealId(UUID customerMealId);

    List<MealProblem> findByStatusOrderByCreatedAt(ProblemStatus status);

    List<MealProblem> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
