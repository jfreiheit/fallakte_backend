package de.htwberlin.fallakte.kfza;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link KfzaAssessment}. */
public interface KfzaAssessmentRepository extends JpaRepository<KfzaAssessment, Integer> {

    /**
     * @param caseId ID des Falls
     * @return Auswertungen des Falls, neueste zuerst
     */
    List<KfzaAssessment> findByCaseIdOrderByCreatedAtDesc(Integer caseId);

    /**
     * @param caseId ID des Falls
     * @return Auswertungen in Speicherreihenfolge (wie Prismas {@code include})
     */
    List<KfzaAssessment> findByCaseIdOrderByIdAsc(Integer caseId);
}
