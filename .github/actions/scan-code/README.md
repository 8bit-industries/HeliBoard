# 🐛 scan-code

Reviews source code for security defects and hazardous patterns, such as
injection, unsafe deserialisation and unquoted shell variables. It applies
only the rule sets for the languages present, which keeps the scan fast and
its findings relevant.

> ℹ️ Scans the whole repository unless explicit paths are given, less the
> paths its exclusions leave out: by default tests, build output, vendored
> code and package managers' downloads.

> ℹ️ Languages are optional. Where none are given, they are detected from
> the file extensions of the tracked files it scans, and the YAML and
> generic rule sets are added. Languages that are given are used exactly as
> given.

> ⚠️ Fails when a given language is not one it knows; the error lists the
> ones it does.

> ⚠️ Fails when it finds no file to scan, once the exclusions are left out.

```yaml
- uses: 8bit-industries/actions/.github/actions/scan-code@main
  with:
    # Optional. Files or directories to scan, one per line.
    # Default: the whole repository.
    paths: src
    # Optional. Languages whose rule sets are applied, for example
    # "terraform bash", and only those. Default: detected from the files.
    languages: ""
```

- **Configuration:**
  none. The rules are the rule sets of
  [opengrep-rules](https://github.com/opengrep/opengrep-rules), and a
  finding is accepted in place: `# nosemgrep: <rule id>` on its line, with
  the reason on the line above.
- **Exclusions:**
  `.github/configs/code-scanner.ignore`
  holds the paths that are not scanned at all, one
  [git glob](https://git-scm.com/docs/gitglossary#Documentation/gitglossary.txt-glob)
  per line, where `*` stays within a directory and `**` crosses directories.
  It adds to the action's own list, the scanner's built-in one: `test/`,
  `tests/`, `testsuite/` and `*_test.go`, `build/`, `dist/`, `vendor/`,
  `*.min.js`, `node_modules/` and the folders of other package managers and
  Python environments, and the folders of version control systems other
  than git, at any depth.

> ⚠️ The pattern format is git's, not the scanner's own ignore format. `*.py`
> leaves out the Python files at the root only; `**/*.py` leaves out every
> one.

> ℹ️ Writes its own `.semgrepignore` at the root of the repository while
> opengrep runs, where opengrep reads it, and takes it away again when the
> scan ends: one that was there comes back as it was. Keep the paths to
> leave out in `.github/configs/code-scanner.ignore`.

When the exclusions leave a file out, the heading says so, with the number
of tracked files left out and each pattern that matched one:

```text
  info:
    rule packs  bash generic yaml (detected)
    ⚠️ skipped  14 files: **/tests/**
```
