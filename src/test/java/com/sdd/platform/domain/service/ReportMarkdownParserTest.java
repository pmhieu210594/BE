package com.sdd.platform.domain.service;

import com.sdd.platform.domain.service.markdown.report.ReportMarkdownParser;
import com.sdd.platform.domain.service.markdown.report.ReportMarkdownParser.ParsedArtifact;
import com.sdd.platform.domain.service.markdown.report.ReportMarkdownParser.ParsingIssue;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ReportMarkdownParserTest {

        private final ReportMarkdownParser parser = new ReportMarkdownParser();

        // ── AC-1: blank/empty content → markdown_empty error → FAILED ─────────────

        @Test
        void parse_emptyContent_returnsStatusFailed() {
                ParsedArtifact parsed = parser.parse("");

                assertThat(parsed.parseStatus()).isEqualTo("FAILED");
                assertThat(parsed.errors()).extracting(ParsingIssue::code).contains("markdown_empty");
        }

        @Test
        void parse_whitespaceOnlyContent_returnsStatusFailed() {
                ParsedArtifact parsed = parser.parse("   \n  \t  ");

                assertThat(parsed.parseStatus()).isEqualTo("FAILED");
                assertThat(parsed.errors()).extracting(ParsingIssue::code).contains("markdown_empty");
        }

        // ── AC-2: warning present → PARTIAL ──────────────────────────────────────

        @Test
        void parse_missingSections_returnsStatusPartial() {
                String content = """
                                ## Summary
                                Present content only in one section.
                                """;

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md");

                assertThat(parsed.parseStatus()).isEqualTo("PARTIAL");
                assertThat(parsed.warnings()).extracting(ParsingIssue::code).contains("required_fields_missing");
        }

        @Test
        void parse_placeholderContent_returnsStatusPartial() throws Exception {
                var resource = ReportMarkdownParserTest.class.getClassLoader()
                                .getResource("test-fixtures/PARSER-REPORT/placeholder-content.md");
                String content = Files.readString(Path.of(resource.toURI()));

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md");

                assertThat(parsed.parseStatus()).isEqualTo("PARTIAL");
                assertThat(parsed.warnings()).extracting(ParsingIssue::code).contains("placeholder_detected");
        }

        // ── AC-3: no warning/error → DRAFT or OFFICIAL ───────────────────────────
        // NOTE: These tests expose ISSUE-1 (section key case mismatch in
        // detectMissingFields).
        // sectionMap() keys are UPPERCASE ("SUMMARY") but ALL_FIELDS uses lowercase
        // ("summary").
        // Expected behavior (per spec): DRAFT / OFFICIAL when all sections valid.
        // Actual behavior (bug): PARTIAL — detectMissingFields() always returns all 8
        // as missing.

        @Test
        void parse_fullValidReport_returnsStatusDraft() throws Exception {
                var resource = ReportMarkdownParserTest.class.getClassLoader()
                                .getResource("test-fixtures/PARSER-REPORT/valid-full-report.md");
                String content = Files.readString(Path.of(resource.toURI()));

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md");

                assertThat(parsed.parseStatus()).isEqualTo("DRAFT");
                assertThat(parsed.errors()).isEmpty();
                assertThat(parsed.warnings()).isEmpty();
        }

        @Test
        void parse_officialMode_returnsStatusOfficial() throws Exception {
                var resource = ReportMarkdownParserTest.class.getClassLoader()
                                .getResource("test-fixtures/PARSER-REPORT/valid-full-report.md");
                String content = Files.readString(Path.of(resource.toURI()));

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md", "official");

                assertThat(parsed.parseStatus()).isEqualTo("OFFICIAL");
        }

        // ── AC-4: sections are always String, never array ─────────────────────────

        @Test
        void parse_sectionWithBulletList_returnsString() throws Exception {
                var resource = ReportMarkdownParserTest.class.getClassLoader()
                                .getResource("test-fixtures/PARSER-REPORT/list-content.md");
                String content = Files.readString(Path.of(resource.toURI()));

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md");

                // sections is Map<String, String> — value must be raw String, not a parsed list
                String risksValue = parsed.sections().get("RISKS");
                assertThat(risksValue)
                                .isNotNull()
                                .isInstanceOf(String.class)
                                .contains("Risk one")
                                .contains("Risk two");
        }

        // ── AC-5: missing field → warning, not error ──────────────────────────────

        @Test
        void parse_missingField_generatesWarningNotError() {
                String content = """
                                ## Summary
                                Present content.
                                """;

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md");

                assertThat(parsed.errors()).isEmpty();
                assertThat(parsed.warnings()).extracting(ParsingIssue::code).contains("required_fields_missing");
        }

        // ── AC-6: ALL_FIELDS = exactly 8 required keys in declared order ──────────

        @Test
        void allFields_containsExactly16RequiredKeys() {
                assertThat(ReportMarkdownParser.ALL_FIELDS)
                                .hasSize(16)
                                .containsExactly(
                                                "EDITED_SUMMARY",
                                                "CORRESPONDING_SPECIFICATION_AC",
                                                "SCOPE_OF_INFLUENCE",
                                                "IMPLEMENTATION_CONTENT",
                                                "REVIEW_RESULTS",
                                                "TEST_RESULTS",
                                                "SECURITY_OPERATIONS_PERSPECTIVE",
                                                "ACCEPTED_RISK",
                                                "OPEN_ISSUES",
                                                "HUMAN_DECISIONS",
                                                "SOURCE_ANALYSIS_LIMITATIONS",
                                                "WHAT_WORKED",
                                                "WHAT_FAILED",
                                                "CANDIDATE_UPDATES_FAILURE_MODE_INDEX",
                                                "CANDIDATE_UPDATES_LIVING_DOCS",
                                                "FINAL_VERDICT");
        }

        // ── AC-7: ticketId inferred from sourcePath ───────────────────────────────

        @Test
        void parse_ticketIdInferredFromSourcePath() {
                ParsedArtifact parsed = parser.parse(
                                "## Summary\nContent.",
                                "docs/changes/PARSER-REPORT/report.md");

                assertThat(parsed.ticketId()).isEqualTo("PARSER-REPORT");
        }

        @Test
        void parse_noTicketIdSource_generatesTicketIdWarning() {
                ParsedArtifact parsed = parser.parse("## Summary\nContent.", null);

                assertThat(parsed.warnings()).extracting(ParsingIssue::code).contains("ticket_id_missing");
        }

        // ── Critical: section key case mismatch diagnostic (ISSUE-1) ─────────────
        // sectionMap() keys are canonical UPPERCASE (e.g. "SUMMARY").
        // ALL_FIELDS uses lowercase ("summary"). detectMissingFields() calls
        // sections.get("summary")
        // which returns null → section always reported missing even when present.
        // This test FAILS if the bug is present, confirming ISSUE-1.

        @Test
        void parse_sectionKeyLookup_detectsMissingFieldsCorrectly() {
                String content = """
                                ## Summary
                                This is the summary content.
                                """;

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md");

                assertThat(parsed.sections())
                                .as("sectionMap() must contain canonical UPPERCASE key for Summary heading")
                                .containsKey("SUMMARY");
                assertThat(parsed.requiredFieldsMissing())
                                .as("Summary section is present — must not be reported as missing (FAIL here = ISSUE-1 confirmed)")
                                .doesNotContain("section:summary");
        }

        @Test
        void parse_reportAliasSections_exportToParsedSummary() {
                String content = """
                                ## 1. Edited summary
                                Content for edited summary.

                                ## 3. Scope of influence
                                Scope content.

                                ## 5. Review results
                                Review passed.

                                ## 6. Test results
                                All tests green.
                                """;

                ParsedArtifact parsed = parser.parse(content, "docs/changes/PARSER-REPORT/report.md");

                assertThat(parsed.parsedSummary()).containsEntry("EDITED_SUMMARY", "Content for edited summary.")
                                .containsEntry("SCOPE_OF_INFLUENCE", "Scope content.")
                                .containsEntry("REVIEW_RESULTS", "Review passed.")
                                .containsEntry("TEST_RESULTS", "All tests green.");
        }
}
