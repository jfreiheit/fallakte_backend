package de.htwberlin.fallakte.documents;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link FormDocument}. */
public interface FormDocumentRepository extends JpaRepository<FormDocument, Integer> {

    /**
     * @param caseId ID des Falls
     * @return Formulare des Falls, zuletzt geänderte zuerst
     */
    List<FormDocument> findByCaseIdOrderByUpdatedAtDesc(Integer caseId);

    /**
     * @param caseId ID des Falls
     * @return Formulare des Falls in Speicherreihenfolge (wie Prismas {@code include})
     */
    List<FormDocument> findByCaseIdOrderByIdAsc(Integer caseId);
}
