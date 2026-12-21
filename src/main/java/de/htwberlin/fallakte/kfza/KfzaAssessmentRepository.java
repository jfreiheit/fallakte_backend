package de.htwberlin.fallakte.kfza;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link KfzaAssessment}. */
public interface KfzaAssessmentRepository extends JpaRepository<KfzaAssessment, Integer> {

    /**
     * Liest die KFZA-Einträge eines Falls mit einem Status, neueste zuerst.
     *
     * @param caseId ID des Falls
     * @param status {@link KfzaAssessment#ABGESCHLOSSEN} für die Auswertungen
     * @return Auswertungen des Falls, neueste zuerst
     */
    List<KfzaAssessment> findByCaseIdAndStatusOrderByCreatedAtDesc(Integer caseId, String status);

    /**
     * Liest die KFZA-Einträge eines Falls mit einem Status in Anlagereihenfolge.
     *
     * @param caseId ID des Falls
     * @param status {@link KfzaAssessment#ABGESCHLOSSEN} für die Auswertungen
     * @return Auswertungen in Speicherreihenfolge (wie Prismas {@code include})
     */
    List<KfzaAssessment> findByCaseIdAndStatusOrderByIdAsc(Integer caseId, String status);

    /**
     * Liest den ersten KFZA-Eintrag eines Falls mit einem Status, etwa den Entwurf.
     *
     * @param caseId ID des Falls
     * @param status Status
     * @return erster Eintrag mit diesem Status (für {@link KfzaAssessment#ENTWURF} der einzige)
     */
    Optional<KfzaAssessment> findFirstByCaseIdAndStatus(Integer caseId, String status);

    /**
     * Liest einen bestimmten KFZA-Eintrag eines Falls mit einem Status.
     *
     * @param id ID
     * @param caseId ID des Falls
     * @param status Status
     * @return Eintrag, wenn er zum Fall gehört und den Status hat
     */
    Optional<KfzaAssessment> findByIdAndCaseIdAndStatus(Integer id, Integer caseId, String status);
}
