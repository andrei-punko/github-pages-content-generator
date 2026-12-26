package by.andd3dfx;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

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
    public void applyInlineBold_wrapsPairsOfAsterisks() {
        assertThat(generator.applyInlineBold("a **b** c")).isEqualTo("a <strong>b</strong> c");
        assertThat(generator.applyInlineBold("**x** only")).isEqualTo("<strong>x</strong> only");
        assertThat(generator.applyInlineBold("no bold")).isEqualTo("no bold");
    }

    @Test
    public void generateIntoFile() throws IOException {
        final String INPUT_FILE_NAME = TEST_RESOURCES_PATH + "input.txt";
        final String TEMPLATE_FILE_NAME = TEST_RESOURCES_PATH + "template.html";
        final String OUTPUT_FILE_NAME = "./target/output.html";

        generator.generate(INPUT_FILE_NAME, TEMPLATE_FILE_NAME, OUTPUT_FILE_NAME);

        String EXPECTED_OUTPUT_FILE_NAME = TEST_RESOURCES_PATH + "expected-output.html";
        checkGeneratedFileContent(OUTPUT_FILE_NAME, EXPECTED_OUTPUT_FILE_NAME);
    }

    private void checkGeneratedFileContent(String generatedFileName, String expectedFileName) throws IOException {
        Path generatedFilePath = Path.of(generatedFileName);
        String[] generatedFileLines = Files.readString(generatedFilePath).split("\n");

        Path expectedFilePath = Path.of(expectedFileName);
        String[] expectedFileLines = Files.readString(expectedFilePath).split("\n");

        System.out.println("Expected lines: " + expectedFileLines.length + "\n" +
                "Generated lines: " + generatedFileLines.length);

        for (int i = 0; i < generatedFileLines.length; i++) {
            assertThat(generatedFileLines[i])
                    .as("Wrong file content for file " + generatedFilePath)
                    .isEqualTo(expectedFileLines[i]);
        }
    }
}
