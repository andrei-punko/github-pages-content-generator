package by.andd3dfx;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class GithubPagesContentGeneratorTest {

    private final String TEST_RESOURCES_PATH = "./src/test/resources/";

    private GithubPagesContentGenerator generator;

    @BeforeEach
    public void setUp() {
        generator = new GithubPagesContentGenerator();
    }

    @Test
    public void generate_escapedBracketIsRenderedAsTextWithoutChangingTags(@TempDir Path tempDir) throws IOException {
        Path input = tempDir.resolve("input.txt");
        Files.writeString(input, String.join("\n",
                "[смирение]",
                "Первый абзац",
                "",
                "\\[Пояснение в квадратных скобках]",
                "Второй абзац",
                "",
                "[другой-тег]",
                "Третий абзац",
                "[незакрытая скобка"));

        String html = generator.generate(input.toString(), TEST_RESOURCES_PATH + "template.html");

        assertThat(html).contains(
                "<p style=\"text-align:justify\" tags=\"смирение\">\nПервый абзац<br/>\n</p>",
                "<p style=\"text-align:justify\" tags=\"смирение\">\n" +
                        "[Пояснение в квадратных скобках]<br/>\nВторой абзац<br/>\n</p>",
                "<p style=\"text-align:justify\" tags=\"другой-тег\">\nТретий абзац<br/>\n" +
                        "[незакрытая скобка<br/>\n</p>");
    }

    @Test
    public void generate_escapesHtmlInTextAndAttributes(@TempDir Path tempDir) throws IOException {
        Path input = tempDir.resolve("input.txt");
        Files.writeString(input, String.join("\n",
                "! Заголовок \"книги\" & <том>",
                "** Раздел <один> & два",
                "*** Подраздел <два>",
                "* Автор & <источник>",
                "[тег \"один\" & <метка>]",
                "текст <script>alert('x')</script> & **жирный <тег>**",
                "",
                "https://example.org/search?q=one&two=2",
                "",
                "IMG folder/a&b\"c.png"));

        String html = generator.generate(input.toString(), TEST_RESOURCES_PATH + "template.html");

        assertThat(html).contains(
                "<title>Заголовок &quot;книги&quot; &amp; &lt;том&gt;</title>",
                "<h1>Раздел &lt;один&gt; &amp; два</h1>",
                "<h2>Подраздел &lt;два&gt;</h2>",
                "<a href=\"#q",
                ">Автор &amp; &lt;источник&gt;</a>",
                "tags=\"тег &quot;один&quot; &amp; &lt;метка&gt;\"",
                "Текст &lt;script&gt;alert('x')&lt;/script&gt; &amp; <strong>жирный &lt;тег&gt;</strong><br/>",
                "<a href=\"https://example.org/search?q=one&amp;two=2\">https://example.org/search?q=one&amp;two=2</a>",
                "<img src=\"folder/a&amp;b&quot;c.png\">");
        assertThat(html).doesNotContain("<script>alert", "<h1>Раздел <один>");
    }

    @Test
    public void generate_keepsLegacyAnchorIdsWhenEscapingAmpersands(@TempDir Path tempDir) throws IOException {
        Path input = tempDir.resolve("anchors.txt");
        Files.writeString(input, String.join("\n",
                "* Отличия одиночных и сдвоенных операндов (например, & и &&)",
                "текст",
                "",
                "* Поверхностное и глубокое копирование (shallow & deep copy)",
                "текст",
                "",
                "* Low & high cardinality in DB",
                "текст"));

        String html = generator.generate(input.toString(), TEST_RESOURCES_PATH + "template.html");

        assertThat(html).contains(
                "href=\"#q-133808543\" id=\"q-133808543\"",
                ">Отличия одиночных и сдвоенных операндов (например, &amp; и &amp;&amp;)</a>",
                "href=\"#q-43537707\" id=\"q-43537707\"",
                "href=\"#q785978863\" id=\"q785978863\"",
                ">Low &amp; high cardinality in DB</a>");
    }

    @Test
    public void applyInlineBold_wrapsPairsOfAsterisks() {
        assertThat(generator.applyInlineBold("a **b** c")).isEqualTo("a <strong>b</strong> c");
        assertThat(generator.applyInlineBold("**x** only")).isEqualTo("<strong>x</strong> only");
        assertThat(generator.applyInlineBold("no bold")).isEqualTo("no bold");
    }

    @Test
    public void generateIntoFile(@TempDir Path tempDir) throws IOException {
        final String INPUT_FILE_NAME = TEST_RESOURCES_PATH + "input.txt";
        final String TEMPLATE_FILE_NAME = TEST_RESOURCES_PATH + "template.html";
        Path output = tempDir.resolve("output.html");

        String content = generator.generate(INPUT_FILE_NAME, TEMPLATE_FILE_NAME, output.toString());

        assertThat(content).isEqualTo(Files.readString(output));
        assertThat(output).content().isEqualTo(Files.readString(Path.of(TEST_RESOURCES_PATH + "expected-output.html")));
    }

    @Test
    public void generate_duplicateTitlesGetDistinctAnchorsAndStateDoesNotLeakBetweenRuns(@TempDir Path tempDir) throws IOException {
        Path repeatedTitlesInput = tempDir.resolve("repeated.txt");
        Files.writeString(repeatedTitlesInput, String.join("\n",
                "* Повторяющийся заголовок",
                "первый",
                "",
                "* Повторяющийся заголовок",
                "второй"));

        String firstHtml = generator.generate(repeatedTitlesInput.toString(), TEST_RESOURCES_PATH + "template.html");
        List<String> anchors = Pattern.compile("id=\"(q[^\"]+)\"").matcher(firstHtml).results()
                .map(match -> match.group(1))
                .toList();

        assertThat(anchors).hasSize(2).doesNotHaveDuplicates();

        Path plainInput = tempDir.resolve("plain.txt");
        Files.writeString(plainInput, "простой текст");
        String secondHtml = generator.generate(plainInput.toString(), TEST_RESOURCES_PATH + "template.html");

        assertThat(secondHtml).contains("<p style=\"text-align:justify\" tags=\"EMPTY\">\nПростой текст<br/>");
    }

    @Test
    public void generate_unclosedCodeBlockThrowsClearException(@TempDir Path tempDir) throws IOException {
        Path input = tempDir.resolve("unclosed.txt");
        Files.writeString(input, "```\nкод без закрывающей границы");

        assertThatThrownBy(() -> generator.generate(input.toString(), TEST_RESOURCES_PATH + "template.html"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Ending '```' was not found!");
    }
}
