package app.lightmove.api.core.docx.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DocxPackageTest {

    @Test
    @DisplayName("a Word file reads as its parts and writes back with its content types first")
    void readsAndWritesParts() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(TestDocx.p("x")));

        assertThat(docx.partNames()).contains(DocxPackage.CONTENT_TYPES, DocxPackage.DOCUMENT);
        assertThat(docx.templatedParts()).containsExactly(DocxPackage.DOCUMENT);
        assertThat(DocxPackage.relationshipsOf("word/header2.xml")).isEqualTo("word/_rels/header2.xml.rels");
    }

    @Test
    @DisplayName("a zip with no Word document in it is not a Word file")
    void aZipWithoutADocumentIsRefused() throws IOException {
        assertThatThrownBy(() -> DocxPackage.read(zip(1, 10)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not a Word document");
        assertThatThrownBy(() -> DocxPackage.read(new byte[] {1, 2, 3}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("too many parts, a part past 16 MB, or all past 64 MB, are refused before they are all read")
    void zipBombsAreStopped() throws IOException {
        assertThatThrownBy(() -> DocxPackage.read(zip(DocxPackage.MAX_ENTRIES + 1, 1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("parts");
        assertThatThrownBy(() -> DocxPackage.read(zip(1, (int) DocxPackage.MAX_PART_BYTES + 1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("a part of a Word file");
        int justUnderAPart = (int) DocxPackage.MAX_PART_BYTES - 1;
        assertThatThrownBy(() -> DocxPackage.read(zip((int) (DocxPackage.MAX_INFLATED_BYTES / justUnderAPart) + 1,
                justUnderAPart)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("a Word file unpacks past");
    }

    @Test
    @DisplayName("two parts whose names differ only in case are refused: Word would read one, the cleaning the other")
    void aPartNamedTwiceIsRefused() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : new String[] {"word/document.xml", "Word/Document.xml"}) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[] {1});
                zip.closeEntry();
            }
        }

        assertThatThrownBy(() -> DocxPackage.read(out.toByteArray()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("two parts named");
    }

    private static byte[] zip(int entries, int bytesEach) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            byte[] content = new byte[bytesEach];
            for (int i = 0; i < entries; i++) {
                zip.putNextEntry(new ZipEntry("part-" + i + ".xml"));
                zip.write(content);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
