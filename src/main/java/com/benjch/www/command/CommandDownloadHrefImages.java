package com.benjch.www.command;

import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.kohsuke.args4j.CmdLineParser;
import org.kohsuke.args4j.Option;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.benjch.www.cli.Command;

public class CommandDownloadHrefImages implements Command {

    private static final Logger LOGGER = LoggerFactory.getLogger(CommandDownloadHrefImages.class);

    private static final String DEFAULT_OUTPUT = "C:\\Users\\NR5145\\HD_D\\benjch\\current\\joypad1";
    private static final Pattern FILE_NAME_FROM_URL = Pattern.compile(".*/([^/?#]+)(?:[?#].*)?$");
    private static final List<String> IMAGE_EXTENSIONS = List.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp", ".tif", ".tiff", ".avif");

    @Option(name = "-baseUrl", usage = "URL de base utilisée pour résoudre les href relatifs", required = false)
    private String baseUrl = "https://www.abandonware-magazines.org";

    @Option(name = "-outputDir", usage = "Répertoire de destination pour les images téléchargées", required = false)
    private String outputDir = DEFAULT_OUTPUT;

    @Option(name = "-html", usage = "Contenu HTML (si absent, lecture du presse-papiers)", required = false)
    private String html;

    @Override
    public void execute() {
        String htmlContent = html;
        if (htmlContent == null || htmlContent.isBlank()) {
            htmlContent = readHtmlFromClipboard();
        }

        if (htmlContent == null || htmlContent.isBlank()) {
            throw new IllegalStateException("Aucun contenu HTML trouvé (argument -html vide et presse-papiers vide)."
            );
        }

        Path target = Path.of(outputDir);
        downloadImagesFromHtml(htmlContent, baseUrl, target);
    }

    @Override
    public String getName() {
        return "downloadHrefImages";
    }

    public static void main(String[] args) {
        CommandDownloadHrefImages command = new CommandDownloadHrefImages();
        CmdLineParser parser = new CmdLineParser(command);
        try {
            parser.parseArgument(args);
        } catch (Exception e) {
            throw new IllegalArgumentException("Arguments invalides: " + e.getMessage(), e);
        }
        command.execute();
    }

    void downloadImagesFromHtml(String htmlContent, String baseUrlValue, Path outputDirectory) {
        try {
            Files.createDirectories(outputDirectory);
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de créer le répertoire de sortie: " + outputDirectory, e);
        }

        Set<String> imageLinks = extractImageLinks(htmlContent, baseUrlValue);
        if (imageLinks.isEmpty()) {
            LOGGER.warn("Aucun href vers une image détecté.");
            return;
        }

        HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30)).build();

        int ok = 0;
        int ko = 0;
        for (String imageUrl : imageLinks) {
            try {
                String fileName = fileNameFromUrl(imageUrl);
                Path destination = nextAvailablePath(outputDirectory, fileName);
                download(client, imageUrl, destination);
                ok++;
                LOGGER.info("Téléchargé: {}", destination);
            } catch (Exception e) {
                ko++;
                LOGGER.error("Échec téléchargement {}: {}", imageUrl, e.getMessage());
            }
        }

        LOGGER.info("Terminé. Téléchargements réussis: {} - en erreur: {}", ok, ko);
    }

    Set<String> extractImageLinks(String htmlContent, String baseUrlValue) {
        Document document = Jsoup.parse(htmlContent, baseUrlValue);
        Set<String> links = new LinkedHashSet<String>();

        for (Element anchor : document.select("a[href]")) {
            String resolved = anchor.absUrl("href");
            if (resolved == null || resolved.isBlank()) {
                continue;
            }
            if (isImageUrl(resolved)) {
                links.add(resolved);
            }
        }

        return links;
    }

    String readHtmlFromClipboard() {
        if (GraphicsEnvironment.isHeadless()) {
            throw new IllegalStateException(
                    "Environnement headless: presse-papiers non accessible. Utilise -html pour fournir le HTML.");
        }
        try {
            Object data = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            return data == null ? null : String.valueOf(data);
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de lire le presse-papiers.", e);
        }
    }

    boolean isImageUrl(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        for (String extension : IMAGE_EXTENSIONS) {
            if (lower.contains(extension + "?") || lower.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    String fileNameFromUrl(String imageUrl) {
        Matcher matcher = FILE_NAME_FROM_URL.matcher(imageUrl);
        if (!matcher.matches()) {
            return "image.bin";
        }
        String raw = matcher.group(1);
        return raw.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    Path nextAvailablePath(Path outputDirectory, String requestedFileName) {
        Path candidate = outputDirectory.resolve(requestedFileName);
        if (!Files.exists(candidate)) {
            return candidate;
        }

        int dot = requestedFileName.lastIndexOf('.');
        String name = dot > 0 ? requestedFileName.substring(0, dot) : requestedFileName;
        String extension = dot > 0 ? requestedFileName.substring(dot) : "";

        int index = 1;
        while (true) {
            Path next = outputDirectory.resolve(name + "_" + index + extension);
            if (!Files.exists(next)) {
                return next;
            }
            index++;
        }
    }

    void download(HttpClient client, String imageUrl, Path destination) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(imageUrl)).GET().timeout(Duration.ofSeconds(60)).build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        int statusCode = response.statusCode();
        if (statusCode < 200 || statusCode >= 300) {
            throw new IOException("HTTP " + statusCode);
        }
        try (InputStream inputStream = response.body()) {
            Files.copy(inputStream, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public List<String> extractImageLinksAsList(String htmlContent, String baseUrlValue) {
        return new ArrayList<String>(extractImageLinks(htmlContent, baseUrlValue));
    }
}
