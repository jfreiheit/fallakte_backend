package de.htwberlin.fallakte.documents;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link FormDocument}. */
public interface FormDocumentRepository extends JpaRepository<FormDocument, Integer> {

    /**
     * Liest die Formulare eines Falls, zuletzt geänderte zuerst.
     *
     * @param caseId ID des Falls
     * @return Formulare des Falls, zuletzt geänderte zuerst
     */
    List<FormDocument> findByCaseIdOrderByUpdatedAtDesc(Integer caseId);

    /**
     * Liest die Formulare eines Falls in Anlagereihenfolge.
     *
     * @param caseId ID des Falls
     * @return Formulare des Falls in Speicherreihenfolge (wie Prismas {@code include})
     */
    List<FormDocument> findByCaseIdOrderByIdAsc(Integer caseId);
}
