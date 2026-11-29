# AI Prompts Report

Every prompt sent to the AI agent (Claude Code) is recorded here verbatim, together with the
decisions taken in answer to the agent's clarifying questions.

---

## Prompt 1: Task definition (Phase 1 and Phase 2)

```
## Main golal:
Create a mobile app in Android Studio. It must be completely free, it's for study. No usage of any skills except standard Anthropic, e. g. strictly no company skills.

## Phase 1:
Pick an area: madicine, cars, ecology, education, trading etc. Sustantitate the choice in 2-3 sentences. The area determines target audience and functional.

Generate a general idea of app. Every ptompts I send to AI Agent must be fixed and saved in report.

Build a conceptual architecture diagram, describe at least 5 main functional requirements in a form of list.

Create public git repo, name must describe the app. Add README file with a short description of idea.

## Phase 2:
Basic implementation.

Let's do it in smalls steps so I can review your work comfortably. Ask me before doing decisions.
```

**Clarifying questions from the agent and the user's answers:**

| Question | Answer |
|---|---|
| Area | Ecology (example idea: eco habit tracker) |
| Tech stack | Kotlin + Jetpack Compose |
| Git repo | Agent creates a public repo on GitHub but asks the user to confirm the name |
| Repo name | `eco-habit-tracker-android` |

**Result:** README.md, docs/requirements.md, docs/architecture.md (Mermaid diagram), PROMPTS.md.

---

## Prompt 2: File access question

```
wait. i can't open files to review, it says it because of permissions settings. how do i configure it?
```

**Result:** No settings change was needed. The agent sent the Phase 1 files directly into the chat for review.
