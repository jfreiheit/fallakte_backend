package de.htwberlin.fallakte.attachments;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Löschen des Ordners eines Falls (#79) – ohne Spring, direkt im Dateisystem. */
class UploadAblageTest {

    @TempDir
    Path tmp;

    @Test
    void loeschtOrdnerMitUnterordnernUndDateien() throws Exception {
        var ablage = new UploadAblage(tmp.resolve("uploads").toString());
        Path ordner = Files.createDirectories(ablage.wurzel().resolve("7/unter"));
        Files.writeString(ordner.resolve("a.pdf"), "a");
        Files.writeString(ordner.getParent().resolve("b.pdf"), "b");
        Path nachbar = Files.createDirectories(ablage.wurzel().resolve("70"));

        assertThat(ablage.ordnerLoeschen(7)).isTrue();

        assertThat(ablage.wurzel().resolve("7")).doesNotExist();
        assertThat(nachbar).isDirectory();
        assertThat(ablage.wurzel()).isDirectory();
    }

    @Test
    void fehlenderOrdnerIstKeinFehler() {
        var ablage = new UploadAblage(tmp.resolve("uploads").toString());
        assertThat(ablage.ordnerLoeschen(42)).isTrue();
    }

    @Test
    void symbolischeLinksWerdenNurAlsLinkEntfernt() throws Exception {
        var ablage = new UploadAblage(tmp.resolve("uploads").toString());
        Path aussen = Files.createDirectories(tmp.resolve("aussen"));
        Path geheim = Files.writeString(aussen.resolve("geheim.pdf"), "geheim");
        Path ordner = Files.createDirectories(ablage.wurzel().resolve("7"));
        Files.createSymbolicLink(ordner.resolve("link-auf-datei"), geheim);
        Files.createSymbolicLink(ordner.resolve("link-auf-ordner"), aussen);
        Files.createSymbolicLink(ablage.wurzel().resolve("8"), aussen);

        assertThat(ablage.ordnerLoeschen(7)).isTrue();
        assertThat(ablage.ordnerLoeschen(8)).isTrue();

        assertThat(ordner).doesNotExist();
        assertThat(ablage.wurzel().resolve("8")).doesNotExist();
        assertThat(geheim).as("Ziel der Links unberührt").hasContent("geheim");
    }
}
