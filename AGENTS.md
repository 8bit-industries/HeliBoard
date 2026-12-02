# keyboard

Our fork of HeliBoard, an Android keyboard. Our own line is the `beta` branch, based on upstream's latest stable release; `main` stays upstream's, untouched. Part of the `keyboard` Project. infra (`8bit-industries/infra`) manages its settings, labels and rulesets with Terraform.

## Agent skills

### Issue tracker and triage labels

GitHub issues on `8bit-industries/keyboard`. No board. The conventions are the same in every repository and live in `8bit-industries/skills`; read both before you create or change an issue, or pick one to work on:

```bash
gh api repos/8bit-industries/skills/contents/docs/agents/issue-tracker.md -H "Accept: application/vnd.github.raw"
gh api repos/8bit-industries/skills/contents/docs/agents/triage-labels.md -H "Accept: application/vnd.github.raw"
```

The `skills` repository is private. Without access, follow the labels and issue types already in use here and ask the maintainer.

### Domain docs

No CONTEXT.md yet: `/domain-modeling` writes it when a term needs pinning down.

### Git workflow

Work in a worktree under `.worktrees/`, never on `main`, on a branch named `<type>/[<issue>-]<slug>`. The rules are the same in every repository; read them before you create a branch or worktree:

```bash
gh api repos/8bit-industries/skills/contents/docs/agents/git-workflow.md -H "Accept: application/vnd.github.raw"
```
