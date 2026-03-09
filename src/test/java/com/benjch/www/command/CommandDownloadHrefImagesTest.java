package com.benjch.www.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class CommandDownloadHrefImagesTest {

    @Test
    void extractImageLinks_shouldKeepHrefTargetsAndIgnoreThumbnailSrc() {
        String html = """
                <html><body>
                  <a href=\"/full/cover001.jpg\"><img src=\"/thumb/cover001.jpg\"></a>
                  <a href=\"https://cdn.example.org/full/cover002.png?download=1\"><img src=\"/thumb/cover002.png\"></a>
                  <a href=\"/affiche_mag.php?mag=84\"><img src=\"/thumb/not-image.jpg\"></a>
                </body></html>
                """;

        CommandDownloadHrefImages command = new CommandDownloadHrefImages();

        List<String> links = command.extractImageLinksAsList(html, "https://www.abandonware-magazines.org");

        assertEquals(2, links.size());
        assertEquals("https://www.abandonware-magazines.org/full/cover001.jpg", links.get(0));
        assertEquals("https://cdn.example.org/full/cover002.png?download=1", links.get(1));
    }

    @Test
    void isImageUrl_shouldSupportQueryString() {
        CommandDownloadHrefImages command = new CommandDownloadHrefImages();

        assertTrue(command.isImageUrl("https://example.com/scan01.jpeg?token=abc"));
    }
}
