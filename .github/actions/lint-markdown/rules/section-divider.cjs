// @ts-check
// 8bit markdown style, rule 6: a horizontal line (---) comes before every
// heading except the first H1, so each section is set apart from the one
// before it.
// The linter run with --fix adds a missing line. See docs/markdown-style.md in 8bit-industries/brand.
//
// Options, in the rule's entry of the markdownlint config:
//   guide  the page a finding links to

"use strict";

const { GUIDE, headingInfo, options } = require("./shared.cjs");

const BLANK = new Set(["lineEnding", "lineEndingBlank", "whitespace"]);

/** @type {import("markdownlint").Rule} */
const sectionDivider = {
  names: ["8BIT006", "section-divider"],
  description: "A horizontal line comes before every heading except the first H1",
  information: new URL("#\uFE0F-headings", GUIDE),
  tags: ["8bit", "headings", "hr"],
  parser: "micromark",
  function: (params, onError) => {
    const { guide } = options("8BIT006", params.config, {
      guide: new URL("#\uFE0F-headings", GUIDE),
    });
    // Top-level tokens only: a heading inside a list or quote is not a section.
    const tokens = params.parsers.micromark.tokens;
    let firstH1 = true;
    tokens.forEach((token, index) => {
      const heading = headingInfo(token);
      if (!heading) return;
      if (heading.level === 1 && firstH1) {
        firstH1 = false;
        return;
      }
      let before = index - 1;
      while (before >= 0 && BLANK.has(tokens[before].type)) before--;
      if (before >= 0 && tokens[before].type === "thematicBreak") return;
      onError({
        lineNumber: token.startLine,
        detail: `Put a line of "---" before the H${heading.level}, with a blank line on each side.`,
        context: params.lines[token.startLine - 1],
        information: guide,
        fixInfo: { editColumn: 1, insertText: "---\n\n" },
      });
    });
  },
};

module.exports = sectionDivider;
