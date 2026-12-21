package de.htwberlin.fallakte.termine;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link Termin}. */
public interface TerminRepository extends JpaRepository<Termin, Integer> {

    /**
     * Liest die Termine eines Falls, nach Datum.
     *
     * @param caseId ID des Falls
     * @return Termine des Falls, frühester zuerst
     */
    List<Termin> findByCaseIdOrderByDatumAsc(Integer caseId);

    /**
     * Liest die Termine eines Falls zu einem BEM-Schritt, nach Datum.
     *
     * @param caseId ID des Falls
     * @param docType BEM-Schritt
     * @return Termine des Falls zu diesem Schritt, frühester zuerst
     */
    List<Termin> findByCaseIdAndDocTypeOrderByDatumAsc(Integer caseId, String docType);
}
