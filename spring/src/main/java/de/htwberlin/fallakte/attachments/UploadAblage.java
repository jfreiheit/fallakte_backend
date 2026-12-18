package de.htwberlin.fallakte.attachments;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Dateien im Upload-Verzeichnis ({@code fallakte.uploads.dir}, Umgebungsvariable {@code UPLOAD_DIR}).
 *
 * <p>Aufbau wie beim Express-Backend: {@code <wurzel>/<caseId>/<storedName>}, damit bestehende Uploads ohne Umzug
 * lesbar bleiben. Dateinamen vergibt nur der Server (UUID + Endung); trotzdem wird jeder Pfad vor dem Zugriff
 * normalisiert und muss im Ordner des Falls liegen – auch ein manipulierter {@code storedName} in der Datenbank
 * führt so nicht aus dem Verzeichnis heraus.
 */
@Component
public class UploadAblage {

    private static final Logger LOG = LoggerFactory.getLogger(UploadAblage.class);

    private final Path wurzel;

    /** @param verzeichnis Upload-Verzeichnis, absolut oder relativ zum Arbeitsverzeichnis */
    public UploadAblage(@Value("${fallakte.uploads.dir}") String verzeichnis) {
        this.wurzel = Path.of(verzeichnis).toAbsolutePath().normalize();
    }

    /** @return absolutes Upload-Verzeichnis */
    public Path wurzel() {
        return wurzel;
    }

    /**
     * Speichert eine Datei unter einem neuen, zufälligen Namen im Ordner des Falls (wird bei Bedarf angelegt).
     *
     * @param caseId Fall-ID
     * @param endung Endung inkl. Punkt, aus dem geprüften MIME-Typ (z. B. {@code .pdf})
     * @param inhalt Dateiinhalt
     * @return vergebener Dateiname ({@code storedName})
     */
    public String speichern(int caseId, String endung, InputStream inhalt) {
        String name = UUID.randomUUID() + endung;
        Path ziel = pfad(caseId, name).orElseThrow();
        try (inhalt) {
            Files.createDirectories(ziel.getParent());
            Files.copy(inhalt, ziel);
            return name;
        } catch (IOException e) {
            loeschen(caseId, name);
            throw new UncheckedIOException("Datei konnte nicht gespeichert werden", e);
        }
    }

    /**
     * @param caseId Fall-ID
     * @param storedName Dateiname aus der Datenbank
     * @return die Datei, wenn sie existiert und im Ordner des Falls liegt
     */
    public Optional<Path> datei(int caseId, String storedName) {
        return pfad(caseId, storedName).filter(Files::isRegularFile);
    }

    /**
     * Löscht eine Datei; Fehler werden nur protokolliert (wie {@code fs.unlink(…, () => {})} bei Express).
     *
     * @param caseId Fall-ID
     * @param storedName Dateiname aus der Datenbank
     */
    public void loeschen(int caseId, String storedName) {
        pfad(caseId, storedName).ifPresent(p -> {
            try {
                Files.deleteIfExists(p);
            } catch (IOException e) {
                LOG.warn("Datei {} konnte nicht gelöscht werden", p, e);
            }
        });
    }

    /** Pfad im Ordner des Falls – leer, wenn {@code storedName} kein schlichter Dateiname ist. */
    private Optional<Path> pfad(int caseId, String storedName) {
        Path ordner = wurzel.resolve(Integer.toString(caseId)).normalize();
        Path p = ordner.resolve(storedName).normalize();
        if (!ordner.startsWith(wurzel) || !p.getParent().equals(ordner)) {
            LOG.warn("Ungültiger Dateiname für Fall {} abgewiesen", caseId);
            return Optional.empty();
        }
        return Optional.of(p);
    }
}
