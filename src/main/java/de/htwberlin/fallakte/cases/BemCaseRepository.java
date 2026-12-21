package de.htwberlin.fallakte.cases;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link BemCase}. */
public interface BemCaseRepository extends JpaRepository<BemCase, Integer> {

    /**
     * Liest die Fälle eines Fallmanagers.
     *
     * @param userId ID des Fallmanagers
     * @return seine Fälle, nach ID aufsteigend
     */
    List<BemCase> findByUserIdOrderByIdAsc(Integer userId);

    /**
     * Zählt die Fälle eines Fallmanagers.
     *
     * @param userId ID des Fallmanagers
     * @return Anzahl seiner Fälle
     */
    long countByUserId(Integer userId);
}
