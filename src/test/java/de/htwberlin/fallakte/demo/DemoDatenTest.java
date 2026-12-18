package de.htwberlin.fallakte.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.htwberlin.fallakte.HttpTestBasis;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** Abbruch ohne Passwörter und kein Seeder außerhalb des Profils {@code dev}. */
class DemoDatenTest {

    private static final String GUT = "x".repeat(DemoDaten.MIN_LAENGE);

    private static DemoDaten mit(String admin, String fallmanager) {
        return new DemoDaten(null, null, null, null, admin, fallmanager);
    }

    @Test
    void ohneOderMitZuKurzemPasswortBrichtDerStartAb() {
        assertThatThrownBy(() -> mit("", GUT)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SEED_ADMIN_PASSWORD");
        assertThatThrownBy(() -> mit(GUT, null)).hasMessageContaining("SEED_FALLMANAGER_PASSWORD");
        assertThatThrownBy(() -> mit("x".repeat(DemoDaten.MIN_LAENGE - 1), GUT)).hasMessageContaining("12 Zeichen");
        assertThatThrownBy(() -> mit(GUT, "   " + "x".repeat(DemoDaten.MIN_LAENGE - 1) + "   "))
                .as("Leerzeichen zählen nicht").hasMessageContaining("SEED_FALLMANAGER_PASSWORD");
        mit(GUT, GUT);
    }

    @Test
    void achtFaelleJeVierProFallmanager() {
        assertThat(DemoDaten.FAELLE).hasSize(8);
        assertThat(DemoDaten.FAELLE.stream().filter(f -> f.fuer().equals("maria.koch"))).hasSize(4);
        assertThat(DemoDaten.FAELLE.stream().filter(f -> f.fuer().equals("stefan.berger"))).hasSize(4);
    }

    /** Im normalen Kontext (ohne {@code dev}) gibt es den Seeder nicht – so auch in Produktion. */
    @Nested
    class OhneProfilDev extends HttpTestBasis {

        @Autowired
        private ApplicationContext kontext;

        @Test
        void keinSeeder() {
            assertThat(kontext.getBeanNamesForType(DemoDaten.class)).isEmpty();
        }
    }
}
