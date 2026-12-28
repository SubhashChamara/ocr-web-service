package biz.ve3.ocr.util;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.content.Media;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class DocumentImageConverter {

    private static final Logger log = LoggerFactory.getLogger(DocumentImageConverter.class);

    // 200 DPI provides an optimal balance of crisp OCR legibility and manageable image payload size
    private static final int DEFAULT_DPI = 200;
    private static final int MAX_PAGES = 10;

    private DocumentImageConverter() {}

    /**
     * Determines whether the uploaded file is a PDF document based on MIME type, filename, or magic header bytes.
     */
    public static boolean isPdf(MultipartFile file, byte[] bytes) {
        String contentType = file.getContentType();
        String filename = file.getOriginalFilename();

        if (contentType != null && (contentType.equalsIgnoreCase("application/pdf")
                || contentType.equalsIgnoreCase("application/x-pdf")
                || contentType.equalsIgnoreCase("application/octet-stream") && filename != null && filename.toLowerCase().endsWith(".pdf"))) {
            return true;
        }

        if (filename != null && filename.toLowerCase().endsWith(".pdf")) {
            return true;
        }

        // PDF Magic Bytes: %PDF (0x25, 0x50, 0x44, 0x46)
        if (bytes != null && bytes.length >= 4) {
            return bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46;
        }

        return false;
    }

    /**
     * Converts a document (scanned PDF or standard image) into a list of Spring AI Media items.
     * Scanned PDFs are rendered page-by-page into high-resolution JPEG images, making them fully
     * compatible with all vision models including OpenAI GPT-4o, Claude Sonnet, and Google Gemini.
     */
    public static List<Media> convertToMediaList(MultipartFile file) throws IOException {
        byte[] bytes = file.getBytes();
        List<Media> mediaList = new ArrayList<>();

        if (isPdf(file, bytes)) {
            log.info("Processing scanned PDF file: {} ({} bytes)", file.getOriginalFilename(), bytes.length);

            try (PDDocument document = Loader.loadPDF(bytes)) {
                PDFRenderer renderer = new PDFRenderer(document);
                int totalPages = document.getNumberOfPages();
                int pageCount = Math.min(totalPages, MAX_PAGES);

                log.info("PDF has {} pages, rendering {} pages to JPEG at {} DPI", totalPages, pageCount, DEFAULT_DPI);

                for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                    BufferedImage bImage = renderer.renderImageWithDPI(pageIndex, DEFAULT_DPI, ImageType.RGB);
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(bImage, "jpeg", baos);
                    byte[] pageJpegBytes = baos.toByteArray();

                    mediaList.add(new Media(MimeTypeUtils.IMAGE_JPEG, new ByteArrayResource(pageJpegBytes)));
                }
            }
        } else {
            String ct = file.getContentType();
            MimeType mimeType = (ct != null && ct.startsWith("image/"))
                    ? MimeTypeUtils.parseMimeType(ct)
                    : MimeTypeUtils.IMAGE_JPEG;

            mediaList.add(new Media(mimeType, new ByteArrayResource(bytes)));
        }

        return mediaList;
    }
}
