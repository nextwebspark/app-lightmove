package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.lightmove.api.RecordingPdfConverter;
import app.lightmove.api.TestPdfs;
import app.lightmove.api.confidentialreport.service.ReportPdfBinder.PdfAttachment;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationFileAttachment;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

/** The report's own pages, then each attachment's, a bookmark to each, and nothing an attachment would run. */
class ReportPdfBinderTest {

    private final RecordingPdfConverter converter = new RecordingPdfConverter();
    private final ReportPdfBinder binder = new ReportPdfBinder(converter);
    private final byte[] report = TestPdfs.pages(3);

    @Test
    void eachAttachmentFollowsTheReportWithABookmarkToItsFirstPage() throws IOException {
        byte[] bound = binder.bind(report, List.of(
                attachment("Curriculum vitae", DocumentFormat.PDF, TestPdfs.pages(2)),
                attachment("Reference – Al Rostamani Group", DocumentFormat.DOCX, new byte[] {'P', 'K', 3, 4}),
                attachment("Certificate", DocumentFormat.JPEG, TestPdfs.jpeg(300, 400))));

        try (PDDocument pdf = Loader.loadPDF(bound)) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(3 + 2 + 1 + 1);
            assertThat(bookmarksOf(pdf)).containsExactly("Confidential report:0", "Curriculum vitae:3",
                    "Reference – Al Rostamani Group:5", "Certificate:6");
        }
        assertThat(converter.converted()).containsExactly(DocumentFormat.DOCX);
    }

    @Test
    void aLandscapeImageGetsALandscapePage() throws IOException {
        byte[] bound = binder.bind(report, List.of(attachment("Certificate", DocumentFormat.PNG,
                TestPdfs.png(1200, 800))));

        try (PDDocument pdf = Loader.loadPDF(bound)) {
            assertThat(pdf.getPage(3).getMediaBox().getWidth()).isGreaterThan(pdf.getPage(3).getMediaBox().getHeight());
        }
    }

    @Test
    void whatAnAttachmentWouldRunWhenOpenedIsLeftBehind() throws IOException {
        byte[] bound = binder.bind(report, List.of(attachment("Reference", DocumentFormat.PDF,
                TestPdfs.runningOnOpen())));

        try (PDDocument pdf = Loader.loadPDF(bound)) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(4);
            assertThat(pdf.getDocumentCatalog().getOpenAction()).isNull();
        }
    }

    @Test
    void whatAnAttachmentWouldRunWhenClickedIsLeftBehindButALinksAddressStays() throws IOException {
        byte[] bound = binder.bind(report, List.of(attachment("Reference", DocumentFormat.PDF,
                TestPdfs.runningFromItsPage())));

        try (PDDocument pdf = Loader.loadPDF(bound)) {
            assertThat(pdf.getDocumentCatalog().getAcroForm()).isNull();
            List<PDAnnotation> annotations = pdf.getPage(3).getAnnotations();
            assertThat(annotations).noneMatch(PDAnnotationFileAttachment.class::isInstance).hasSize(3);
            assertThat(annotations).allSatisfy(annotation -> {
                assertThat(annotation.getCOSObject().containsKey(COSName.AA)).isFalse();
                if (annotation.getCOSObject().getDictionaryObject(COSName.PARENT) instanceof COSDictionary parent) {
                    assertThat(parent.containsKey(COSName.AA)).isFalse();
                }
            });
            assertThat(annotations).filteredOn(PDAnnotationLink.class::isInstance)
                    .extracting(link -> ((PDAnnotationLink) link).getAction())
                    .filteredOn(Objects::nonNull).singleElement().isInstanceOf(PDActionURI.class);
        }
    }

    @Test
    void aPasswordOnTheFileOrOnlyOnItsPermissionsIsRefusedNamingTheDocument() {
        UUID locked = UUID.randomUUID();
        assertRefused(() -> binder.bind(report, List.of(new PdfAttachment(locked, "Reference", DocumentFormat.PDF,
                        () -> new ByteArrayInputStream(TestPdfs.withPassword("open-me"))))),
                ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED, locked);
        assertRefused(() -> binder.pagesOf(locked, DocumentFormat.PDF,
                        () -> new ByteArrayInputStream(TestPdfs.withPassword(""))),
                ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED, locked);
    }

    @Test
    void anAttachmentOverItsPagesIsRefused() {
        UUID longOne = UUID.randomUUID();
        assertRefused(() -> binder.pagesOf(longOne, DocumentFormat.PDF, () -> new ByteArrayInputStream(
                        TestPdfs.pages(ReportPdfBinder.MOST_PAGES_PER_ATTACHMENT + 1))),
                ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_TOO_LONG, longOne);
    }

    @Test
    void attachmentsTogetherOverThePagesAPdfCarriesAreRefused() {
        List<PdfAttachment> many = new ArrayList<>();
        for (int i = 0; i * ReportPdfBinder.MOST_PAGES_PER_ATTACHMENT <= ReportPdfBinder.MOST_ATTACHED_PAGES; i++) {
            many.add(attachment("Other", DocumentFormat.PDF,
                    TestPdfs.pages(ReportPdfBinder.MOST_PAGES_PER_ATTACHMENT)));
        }

        assertThatThrownBy(() -> binder.bind(report, many)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.getCode()).isEqualTo(ErrorCode.CONFIDENTIAL_REPORT_PDF_TOO_LARGE));
    }

    @Test
    void anImageClaimingAHugeRasterIsRefusedBeforeItIsDecoded() {
        UUID huge = UUID.randomUUID();
        assertRefused(() -> binder.pagesOf(huge, DocumentFormat.PNG,
                        () -> new ByteArrayInputStream(TestPdfs.pngClaiming(20_000, 20_000))),
                ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, huge);
    }

    @Test
    void aFileThatIsNotTheFormatItWasFiledAsIsUnreadable() {
        UUID broken = UUID.randomUUID();
        assertRefused(() -> binder.bind(report, List.of(new PdfAttachment(broken, "Other", DocumentFormat.PDF,
                        () -> new ByteArrayInputStream("not a pdf".getBytes())))),
                ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, broken);
    }

    @Test
    void aWordFileTheConverterCannotReadIsUnreadableToo() {
        converter.refuseWith(ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE);
        UUID damaged = UUID.randomUUID();

        assertRefused(() -> binder.bind(report, List.of(new PdfAttachment(damaged, "Other", DocumentFormat.DOCX,
                        () -> new ByteArrayInputStream(new byte[] {'P', 'K', 3, 4})))),
                ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, damaged);
    }

    @Test
    void aWordFileCountsNoPagesUntilItIsLaidOut() {
        assertThat(binder.pagesOf(UUID.randomUUID(), DocumentFormat.DOCX,
                () -> new ByteArrayInputStream(new byte[] {'P', 'K', 3, 4}))).isZero();
        assertThat(binder.pagesOf(UUID.randomUUID(), DocumentFormat.PDF,
                () -> new ByteArrayInputStream(TestPdfs.pages(4)))).isEqualTo(4);
        assertThat(converter.converted()).isEmpty();
    }

    private static PdfAttachment attachment(String bookmark, DocumentFormat format, byte[] content) {
        return new PdfAttachment(UUID.randomUUID(), bookmark, format, () -> new ByteArrayInputStream(content));
    }

    private static List<String> bookmarksOf(PDDocument pdf) throws IOException {
        List<String> titles = new ArrayList<>();
        for (PDOutlineItem item : pdf.getDocumentCatalog().getDocumentOutline().children()) {
            titles.add(item.getTitle() + ":" + pdf.getPages().indexOf(item.findDestinationPage(pdf)));
        }
        return titles;
    }

    private static void assertRefused(ThrowingCallable call, ErrorCode code, UUID documentId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, refused -> {
            assertThat(refused.getCode()).isEqualTo(code);
            assertThat(refused.getProperties()).containsEntry("documentId", documentId);
        });
    }
}
