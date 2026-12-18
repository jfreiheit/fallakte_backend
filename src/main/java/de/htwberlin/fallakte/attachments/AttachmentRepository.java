package de.htwberlin.fallakte.attachments;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link Attachment}. */
public interface AttachmentRepository extends JpaRepository<Attachment, Integer> {

    /**
     * @param caseId ID des Falls
     * @return Dokumente des Falls, neueste zuerst
     */
    List<Attachment> findByCaseIdOrderByUploadedAtDesc(Integer caseId);

    /**
     * @param caseId ID des Falls
     * @param docType BEM-Schritt
     * @return Dokumente des Falls zu diesem Schritt, neueste zuerst
     */
    List<Attachment> findByCaseIdAndDocTypeOrderByUploadedAtDesc(Integer caseId, String docType);
}
