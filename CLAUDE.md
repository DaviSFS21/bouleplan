# Bouléplan — Claude Code notes

@AGENTS.md

## Claude Code specifics
- Model per role: implementers and the verifier run on Sonnet; the independent reviewer runs on Fable; the coordinator is the main session.
- Run the implementers, the verifier and the reviewer as background subagents. Each brief says which files the agent owns and that it never commits, stashes or checks out: the main session commits each finished part.
