package com.sdd.platform.domain.service;

import com.sdd.platform.domain.service.markdown.reviewchecklist.ReviewChecklistMarkdownParser;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewChecklistMarkdownParserTest {

        private final ReviewChecklistMarkdownParser parser = new ReviewChecklistMarkdownParser();

        @Test
        void parse_validChecklist_coversCoreEnvelope() {
                String markdown = """
                                # Review Checklist
                                **Ticket ID**: PARSER-REVIEW-CHECKLIST

                                ## 1. Specification/AC Matching
                                core alignment verified

                                ## 2. General System Review
                                summary of general review

                                ## 3. FE Review
                                frontend review items

                                ## 4. BE/API Review
                                backend review items

                                ## 5. DB/Migration Review
                                database review items

                                ## 6. Security/Privacy Review
                                security review items

                                ## 7. Operation/Maintenance Review
                                maintenance review items

                                ## 8. Test Review
                                test review items

                                ## 9. Documentation/Traceability Review
                                documentation review items

                                ## 10. Release/Rollback Review
                                rollback review items

                                ## 11. Number/Input Check
                                boundary values validated

                                ## 12. Character Type/Encoding/Locale
                                encoding handled correctly

                                ## 13. Literal/Magic Number
                                no magic numbers introduced

                                ## 14. Operation/Maintainability
                                operational runbook updated

                                ## 15. Severity Definition
                                severity levels documented

                                ## Security
                                Secure coding practices applied.

                                ## Test
                                Unit tests added.

                                ## Performance
                                No regression detected.
                                """;

                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                markdown,
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md",
                                "official");

                assertThat(parsed.ticketId()).isEqualTo("PARSER-REVIEW-CHECKLIST");
                assertThat(parsed.parseMode()).isEqualTo("official");
                assertThat(parsed.artifactExists()).isTrue();
                assertThat(parsed.artifactStatus()).isEqualTo("present");

                assertThat(parsed.sections()).containsKeys(
                                "SPECIFICATION_AC_MATCHING",
                                "GENERAL_SYSTEM_REVIEW",
                                "FE_REVIEW",
                                "BE_API_REVIEW",
                                "DB_MIGRATION_REVIEW",
                                "SECURITY_PRIVACY_REVIEW",
                                "OPERATION_MAINTENANCE_REVIEW",
                                "TEST_REVIEW",
                                "DOCUMENTATION_TRACEABILITY_REVIEW",
                                "RELEASE_ROLLBACK_REVIEW");
                assertThat(parsed.requiredFieldsMissing()).isEmpty();
                assertThat(parsed.errors()).isEmpty();

                assertThat(parsed.parsedSummary())
                                .containsEntry("ticket_id", "PARSER-REVIEW-CHECKLIST")
                                .containsEntry("missing_required_count", 0)
                                .containsEntry("has_missing_required_sections", false)
                                .containsEntry("security_review_checked", false)
                                .containsEntry("test_review_checked", false);

                assertThat((Integer) parsed.parsedSummary().get("section_count"))
                                .isGreaterThanOrEqualTo(13);
        }

        @Test
        void parse_reviewChecklist_marksSectionsUnchecked_whenAnyCheckboxRemainsOpen() {
                String markdown = """
                                # Review Checklist
                                **Ticket ID**: PARSER-REVIEW-CHECKLIST

                                ## Security
                                OK

                                ## Test
                                OK

                                ## Performance
                                OK

                                ## 6. Security/Privacy Review
                                - [X] No secrets are logged
                                - [ ] No PII is exposed

                                ## 8. Test Review
                                - [X] Boundary tests exist
                                - [V] Negative-path tests exist
                                """;

                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                markdown,
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md",
                                "official");

                assertThat(parsed.parsedSummary())
                                .containsEntry("security_review_checked", false)
                                .containsEntry("test_review_checked", true);
        }

        @Test
        void parse_missingFields_generatesWarnings() {
                String markdown = """
                                # Review Checklist
                                **Ticket ID**: PARSER-REVIEW-CHECKLIST

                                ## Security
                                OK
                                """;

                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                markdown,
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md");

                assertThat(parsed.requiredFieldsMissing())
                                .contains("section:SPECIFICATION_AC_MATCHING", "section:SEVERITY_DEFINITION");

                assertThat(parsed.warnings())
                                .extracting(ReviewChecklistMarkdownParser.ParsingIssue::code)
                                .contains("required_fields_missing");

                assertThat(parsed.parseStatus()).isEqualTo("PARTIAL");
        }

        @Test
        void parse_detectsPlaceholder() {
                String markdown = """
                                # Review Checklist
                                **Ticket ID**: PARSER-REVIEW-CHECKLIST

                                ## Security
                                <TODO>

                                ## Test
                                OK

                                ## Performance
                                OK
                                """;

                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                markdown,
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md");

                assertThat(parsed.placeholders()).isNotEmpty();
                assertThat(parsed.warnings())
                                .extracting(ReviewChecklistMarkdownParser.ParsingIssue::code)
                                .contains("placeholder_detected");
        }

        @Test
        void parse_ticketId_inferredFromPath_whenMissingInContent() {
                String markdown = """
                                # Review Checklist

                                ## Security
                                OK

                                ## Test
                                OK

                                ## Performance
                                OK
                                """;

                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                markdown,
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md");

                assertThat(parsed.ticketId()).isEqualTo("PARSER-REVIEW-CHECKLIST");
        }

        @Test
        void parse_checksDynamicChildren_underGeneralSystemReview() {
                String markdown = """
                                # Review Checklist
                                **Ticket ID**: PARSER-REVIEW-CHECKLIST

                                ## 2. General System Review

                                ### 2.1. Number/Input Check

                                ## 3. FE Review
                                OK

                                ## 4. BE/API Review
                                OK

                                ## 5. DB/Migration Review
                                OK

                                ## 6. Security/Privacy Review
                                OK

                                ## 7. Operation/Maintenance Review
                                OK

                                ## 8. Test Review
                                OK

                                ## 9. Documentation/Traceability Review
                                OK

                                ## 10. Release/Rollback Review
                                OK
                                """;

                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                markdown,
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md");

                assertThat(parsed.requiredFieldsMissing())
                                .contains("section:NUMBER_INPUT_CHECK");
                assertThat(parsed.warnings())
                                .extracting(ReviewChecklistMarkdownParser.ParsingIssue::code)
                                .contains("required_fields_missing");
        }

        @Test
        void parse_generalSystemReview_headingOnlyParentIsNotMissing_whenChildrenHaveBody() {
                String markdown = """
                                # Review Checklist
                                **Ticket ID**: PARSER-REVIEW-CHECKLIST

                                ## 2. General System Review

                                ### 2.1. Number/Input Check
                                - [x] Count validation is present

                                ## 3. FE Review
                                OK

                                ## 4. BE/API Review
                                OK

                                ## 5. DB/Migration Review
                                OK

                                ## 6. Security/Privacy Review
                                OK

                                ## 7. Operation/Maintenance Review
                                OK

                                ## 8. Test Review
                                OK

                                ## 9. Documentation/Traceability Review
                                OK

                                ## 10. Release/Rollback Review
                                OK
                                """;

                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                markdown,
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md");

                assertThat(parsed.requiredFieldsMissing())
                                .doesNotContain("section:GENERAL_SYSTEM_REVIEW");
                assertThat(parsed.warnings())
                                .extracting(ReviewChecklistMarkdownParser.ParsingIssue::code)
                                .contains("required_fields_missing");
        }

        @Test
        void parse_emptyContent_resultsInMissingArtifact() {
                ReviewChecklistMarkdownParser.ParsedArtifact parsed = parser.parse(
                                "",
                                "docs/changes/PARSER-REVIEW-CHECKLIST/review-checklist.md");

                assertThat(parsed.artifactExists()).isFalse();
                assertThat(parsed.artifactStatus()).isEqualTo("missing");
        }
}
