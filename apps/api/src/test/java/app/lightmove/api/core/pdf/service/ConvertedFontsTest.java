package app.lightmove.api.core.pdf.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** The fonts a template is warned about follow what the converter image installs. */
class ConvertedFontsTest {

    private static final Path FONTS_LOCK = Path.of("../../ops/pdf-converter/fonts.lock");

    @Test
    void everyFamilyTheConverterInstallsIsOneItDraws() throws IOException {
        Files.readAllLines(FONTS_LOCK).stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .map(line -> line.split(" ")[1])
                .filter(file -> file.endsWith(".ttf"))
                .map(file -> file.substring(0, file.indexOf('-')).replaceAll("([a-z])([A-Z])", "$1 $2")
                        .toLowerCase(Locale.ROOT))
                .distinct()
                .forEach(family -> assertThat(ConvertedFonts.draws(family)).as(family).isTrue());
        assertThat(ConvertedFonts.draws("Calibri")).isTrue();
        assertThat(ConvertedFonts.draws("Gotham")).isFalse();
    }
}
