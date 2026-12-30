# Alfie Android

Native Android storefront backed by the Alfie GraphQL BFF. `README.md` covers setup, modules and
build commands; `GLOSSARY.md` fixes the domain vocabulary.

---

## Agent skills

Plugin setup: `README.md` §Setup → Agent skills. This repo's own skills are in `.agents/skills/`
(`.claude/skills` links there). `alfie-arch-review` runs weekly in `.github/workflows/arch-review.yml`.

### Issue tracker

Jira (`ALFMOB`) owns what to build; specs and tickets are GitHub issues derived from it. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default labels, applied on GitHub issues. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` at the root, ADRs in `docs/adr/`. See `docs/agents/domain.md`.
