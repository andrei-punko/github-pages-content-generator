package by.andd3dfx;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Usage example:
 * java -jar github-pages-content-generator.jar inputFileName templateFileName htmlOutputFileName
 */
public class GithubPagesContentGenerator {

    private static final String TITLE_PLACEHOLDER = "***TITLE_PLACEHOLDER***";
    private static final String PLACEHOLDER_STRING = "***CONTENT_PLACEHOLDER***";
    private Map<String, Integer> headerToAmountMap = new HashMap<>();
    private String currentTags = "EMPTY";

    /** Inline **bold** (Markdown-style); must not match H1 prefix {@code "** "} handled earlier. */
    private static final Pattern INLINE_BOLD = Pattern.compile("\\*\\*([^*]+)\\*\\*");

    public String generate(String inputFileName, String templateFileName) throws IOException {
        headerToAmountMap.clear();
        currentTags = "EMPTY";
        linkCounter = 0;

        String title = "";
        StringBuilder outputBuffer = new StringBuilder();
        try (
                var inputFileReader = new BufferedReader(new FileReader(inputFileName, UTF_8));
        ) {
            String line;
            StringBuilder pBuffer = new StringBuilder();

            while ((line = inputFileReader.readLine()) != null) {

                if (line.isBlank()) {
                    dumpBufferIntoOutputFile(pBuffer, outputBuffer);
                    continue;
                }

                if (line.startsWith("! ")) {
                    title = line.substring(2);
                    continue;
                }

                if (line.startsWith("** ")) {
                    processH1Block(line, pBuffer, outputBuffer);
                    continue;
                }

                if (line.startsWith("*** ")) {
                    processH2Block(line, pBuffer, outputBuffer);
                    continue;
                }

                // Title of new block
                if (line.startsWith("* ") || line.startsWith("- ")) {
                    processTitleBlock(line, pBuffer, outputBuffer);
                    continue;
                }

                // Start of CODE block
                if (line.startsWith("```")) {
                    processCodeBlock(inputFileReader, pBuffer);
                    continue;
                }

                if (line.startsWith("IMG")) {
                    processImageBlock(line, pBuffer);
                    continue;
                }

                if (line.startsWith("\\[")) {
                    line = line.substring(1);
                } else if (line.startsWith("[") && line.endsWith("]")) {
                    currentTags = line.substring(1, line.length() - 1);
                    continue;
                }

                processUsualLine(line, pBuffer);
            }

            dumpBufferIntoOutputFile(pBuffer, outputBuffer);
            System.out.printf("Links generated: %d%n", linkCounter);

            String templateContent = Files.readString(Path.of(templateFileName), UTF_8);
            return templateContent
                    .replace(TITLE_PLACEHOLDER, escapeHtmlAttribute(title))
                    .replace(PLACEHOLDER_STRING, outputBuffer.toString());
        }
    }

    private void processImageBlock(String line, StringBuilder pBuffer) {
        pBuffer.append(wrapWithImg(line.replaceFirst("IMG\\s+", "")));
    }

    private void processH1Block(String line, StringBuilder pBuffer, StringBuilder outputBuffer) {
        outputBuffer.append(wrapWitH1(escapeHtmlText(line.substring(3))));
    }

    private void processH2Block(String line, StringBuilder pBuffer, StringBuilder outputBuffer) {
        outputBuffer.append(wrapWitH2(escapeHtmlText(line.substring(4))));
    }

    private void processUsualLine(String line, StringBuilder pBuffer) {
        if (line.startsWith("http://") || line.startsWith("https://")) {
            pBuffer.append(formatLink(line)).append("<br/>\n");
            return;
        }

        // Usual line: escape, optional **bold**, then capitalize
        line = applyInlineBold(escapeHtmlText(line));
        pBuffer.append(capitalize(line)).append("<br/>\n");
    }

    private void processTitleBlock(String line, StringBuilder pBuffer, StringBuilder outputBuffer) {
        dumpBufferIntoOutputFile(pBuffer, outputBuffer);

        // Keep anchor hashes compatible with published links by hashing the pre-&-escaping title text
        String title = line.substring(2);
        String legacyAnchorSource = applyInlineBold(escapeAngleBrackets(title));
        String formattedTitle = applyInlineBold(escapeHtmlText(title));
        pBuffer.append(wrapWithB(formattedTitle, legacyAnchorSource));
    }

    private void dumpBufferIntoOutputFile(StringBuilder pBuffer, StringBuilder outputBuffer) {
        if (!pBuffer.isEmpty()) {
            outputBuffer.append(wrapWithP(pBuffer.toString()));
            pBuffer.setLength(0);
        }
    }

    public String generate(String inputFileName, String templateFileName, String htmlOutputFileName) throws IOException {
        try (var writer = new BufferedWriter(new FileWriter(htmlOutputFileName, UTF_8));) {
            String content = generate(inputFileName, templateFileName);
            writer.write(content);
            return content;
        }
    }

    private void processCodeBlock(BufferedReader reader, StringBuilder pBuffer) throws IOException {
        String line;
        StringBuilder codeTagBuffer = new StringBuilder();
        boolean codeTagStarted = true;
        while ((line = reader.readLine()) != null) {
            // End of CODE block
            if (line.startsWith("```")) {
                pBuffer.append(wrapWithCode(codeTagBuffer.toString()));
                codeTagStarted = false;
                break;
            }

            codeTagBuffer.append(line).append("\n");
        }

        // After end of previous while <code> block should be ended
        if (codeTagStarted) {
            throw new IllegalStateException("Ending '```' was not found!");
        }
    }

    private String wrapWithImg(String substring) {
        return String.format("<img src=\"%s\"><br/>\n", escapeHtmlAttribute(substring));
    }

    private String wrapWitH1(String substring) {
        return String.format("<h1>%s</h1><hr/>\n", substring);
    }

    private String wrapWitH2(String substring) {
        return String.format("<h2>%s</h2><hr/>\n", substring);
    }

    private String escapeAngleBrackets(String str) {
        return str
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private String escapeHtmlText(String str) {
        return str
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private String escapeHtmlAttribute(String str) {
        return escapeHtmlText(str)
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     * Turns {@code **text**} into {@code <strong>text</strong>}. Nested asterisks inside the span are not supported.
     */
    String applyInlineBold(String str) {
        var m = INLINE_BOLD.matcher(str);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (m.find()) {
            sb.append(str, last, m.start());
            sb.append("<strong>").append(m.group(1)).append("</strong>");
            last = m.end();
        }
        sb.append(str.substring(last));
        return sb.toString();
    }

    private String wrapWithCode(String str) {
        return String.format("<code>%s</code>\n", escapeHtmlText(str));
    }

    private int linkCounter = 0;

    private String wrapWithB(String formattedLine, String anchorSource) {
        linkCounter++;
        int linkId = determineLinkId(anchorSource);
        return String.format("<a href=\"#q%d\" id=\"q%d\" class=\"a-title\">%s</a><br/>\n",
                linkId, linkId, capitalize(formattedLine));
    }

    private int determineLinkId(String line) {
        if (headerToAmountMap.containsKey(line)) {
            headerToAmountMap.put(line, headerToAmountMap.get(line) + 1);
            return Objects.hash(line, headerToAmountMap.get(line));
        }

        headerToAmountMap.put(line, 1);
        return line.hashCode();
    }

    private String wrapWithP(String str) {
        return String.format("<p style=\"text-align:justify\" tags=\"%s\">\n%s</p>\n",
                escapeHtmlAttribute(currentTags), str);
    }

    private String formatLink(String line) {
        var decodedStr = URLDecoder.decode(line, UTF_8);
        var decodedNEscapedStr = decodedStr.replace("+", "%2B");
        return String.format("<a href=\"%s\">%s</a>",
                escapeHtmlAttribute(decodedNEscapedStr), escapeHtmlText(decodedStr));
    }

    private String capitalize(String str) {
        // After applyInlineBold the line may start with "<strong>…"; do not strip the first character
        if (str.startsWith("<")) {
            return str;
        }
        if (str.isEmpty()) {
            return str;
        }
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            throw new IllegalArgumentException("Wrong amount of incoming params: " +
                    "inputFileName, templateFileName and htmlOutputFileName should be populated!");
        }

        String inputFileName = args[0];
        String templateFileName = args[1];
        String htmlOutputFileName = args[2];

        new GithubPagesContentGenerator()
                .generate(inputFileName, templateFileName, htmlOutputFileName);
    }
}
