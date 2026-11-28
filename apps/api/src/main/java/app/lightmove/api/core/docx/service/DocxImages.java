package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.TemplateImage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Puts a template's pictures in place: each image is written once into {@code word/media}, related from every part that
 * shows it, and drawn inside the box the template's own picture took, its proportions kept. A linked picture, a crop or
 * an SVG copy of the old picture would each keep showing what the template held, so all three are dropped.
 */
final class DocxImages {

    static final String IMAGE_RELATIONSHIP = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image";
    private static final String PICTURE = "http://schemas.openxmlformats.org/drawingml/2006/picture";

    private final DocxPackage docx;
    private final Map<String, String> mediaByDigest = new HashMap<>();
    private final Map<String, Document> relationshipsByPart = new LinkedHashMap<>();
    private final Map<String, String> relationshipIds = new HashMap<>();

    DocxImages(DocxPackage docx) {
        this.docx = docx;
    }

    /** Draws {@code image} in {@code drawing}, a {@code w:drawing} of {@code partName}. */
    void place(String partName, Element drawing, TemplateImage image) {
        Element blip = DocxXml.descendants(drawing, DocxXml.A, "blip").stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("a picture with no image in it"));
        String relationshipId = relationshipFor(partName, mediaFor(image));
        blip.removeAttributeNS(DocxXml.R, "link");
        embed(blip, relationshipId);
        DocxXml.children(blip, DocxXml.A, "extLst").forEach(blip::removeChild);
        for (Element crop : DocxXml.descendants(drawing, DocxXml.A, "srcRect")) {
            crop.getParentNode().removeChild(crop);
        }
        fit(drawing, image);
    }

    /** Writes back every relationships part a picture was added to. */
    void finish() {
        relationshipsByPart.forEach(docx::putXml);
    }

    /** Under the prefix the part already binds to relationships, so the attribute never names an undeclared one. */
    private static void embed(Element blip, String relationshipId) {
        String prefix = blip.lookupPrefix(DocxXml.R);
        if (prefix == null) {
            prefix = "r";
            blip.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:r", DocxXml.R);
        }
        blip.setAttributeNS(DocxXml.R, prefix + ":embed", relationshipId);
    }

    private static void fit(Element drawing, TemplateImage image) {
        Element extent = DocxXml.descendants(drawing, DocxXml.WP, "extent").stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("a picture with no size"));
        long boxWidth = Long.parseLong(extent.getAttribute("cx"));
        long boxHeight = Long.parseLong(extent.getAttribute("cy"));
        double scale = Math.min((double) boxWidth / image.widthPx(), (double) boxHeight / image.heightPx());
        String width = Long.toString(Math.max(1, Math.round(image.widthPx() * scale)));
        String height = Long.toString(Math.max(1, Math.round(image.heightPx() * scale)));
        extent.setAttribute("cx", width);
        extent.setAttribute("cy", height);
        for (Element shape : DocxXml.descendants(drawing, PICTURE, "spPr")) {
            for (Element size : DocxXml.descendants(shape, DocxXml.A, "ext")) {
                size.setAttribute("cx", width);
                size.setAttribute("cy", height);
            }
        }
    }

    private String mediaFor(TemplateImage image) {
        return mediaByDigest.computeIfAbsent(digest(image.content()) + "." + image.extension(), key -> {
            String name = "media/uncava-image-" + (mediaByDigest.size() + 1) + "." + image.extension();
            docx.put("word/" + name, image.content());
            docx.declareExtension(image.extension(), image.contentType());
            return name;
        });
    }

    private String relationshipFor(String partName, String mediaTarget) {
        return relationshipIds.computeIfAbsent(partName + "→" + mediaTarget, key -> {
            Document relationships = relationshipsByPart.computeIfAbsent(DocxPackage.relationshipsOf(partName),
                    name -> docx.xml(name).orElseGet(DocxImages::emptyRelationships));
            String id = "rIdUncava" + (relationshipIds.size() + 1);
            Element relationship = relationships.createElementNS(DocxXml.PACKAGE_RELATIONSHIPS, "Relationship");
            relationship.setAttribute("Id", id);
            relationship.setAttribute("Type", IMAGE_RELATIONSHIP);
            relationship.setAttribute("Target", mediaTarget);
            relationships.getDocumentElement().appendChild(relationship);
            return id;
        });
    }

    private static Document emptyRelationships() {
        return DocxXml.parse(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\""
                + DocxXml.PACKAGE_RELATIONSHIPS + "\"/>").getBytes(StandardCharsets.UTF_8));
    }

    private static String digest(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
