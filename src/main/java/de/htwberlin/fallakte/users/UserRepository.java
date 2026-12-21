package de.htwberlin.fallakte.users;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Datenzugriff auf {@link User}. */
public interface UserRepository extends JpaRepository<User, Integer> {

    /**
     * Sucht einen Benutzer über den Anmeldenamen.
     *
     * @param username Anmeldename
     * @return der Benutzer, falls vorhanden
     */
    Optional<User> findByUsername(String username);

    /**
     * Listet die Benutzer einer Rolle, nach Namen.
     *
     * @param role Rolle
     * @return alle Benutzer dieser Rolle, nach Anmeldename aufsteigend
     */
    List<User> findByRoleOrderByUsernameAsc(UserRole role);
}
