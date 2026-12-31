# Issue tracker: Linear

Issues, specs, and decision maps for HelStop live in Linear under team `JON` (`JonatanKvak Workspace`). Pull requests live on GitHub (`jonatankvak/HelStop`) and reference `JON-<id>` per `docs/adr/0001-ci-cd-verification-and-release-pipeline.md`.

Use the **Linear MCP** tools (`CreateIssue`, `UpdateIssue`, `RetrieveEntities`, `ListIssues`, `PostComment`, `ListIssueLabels`, `GetCurrentUser`) for full support of sub-issues and native blocking relationships. In T3 Code, also call `link_issue` for every issue you file or take on, and use `read_issue` / `list_issues` / `comment_on_issue` / `set_issue_state` when sufficient.

## Conventions

- **Team**: Always target team key `JON` (never file GitHub Issues for HelStop task tracking).
- **Create an issue**: Linear MCP `CreateIssue` with `team: { key: "JON" }`, `title`, and Markdown `description`. Call `link_issue` in T3 Code when working on or filing it.
- **Read an issue**: `read_issue` (by `JON-<id>` or URL) or Linear MCP `RetrieveEntities` (`entities: [{ type: "Issue", id: "JON-<id>" }]`; introspect fields with `DescribeEntityTypes` before using `selectByType` for descriptions, comments, children, or relations).
- **List issues**: `list_issues` or Linear MCP `ListIssues` with `view: { type: "Team", teamId: "d9d80fd4-9ad8-402a-a176-25b17fcc6280", facet: "active" }` (or `"backlog"` / `"all"`).
- **Sub-issues**: Pass `parent: { id: "<parent-uuid>" }` in `CreateIssue` (or `UpdateIssue`) using the parent issue's UUID.
- **Blocking**: Use Linear's **native blocking relationships**. Pass `relationships: [{ isBlockedBy: "<blocker-uuid>" }]` in `CreateIssue` (or `issueRelations: [{ isBlockedBy: "<blocker-uuid>" }]` in `UpdateIssue`), creating blockers first so their UUIDs exist. A ticket is unblocked when every blocking issue is in a `completed` or `canceled` state.
- **Comment on an issue**: `comment_on_issue` or Linear MCP `PostComment` with `target: { type: "Issue", id: "<issue-uuid>" }`.
- **Labels**: Existing workspace labels are `Feature`, `Improvement`, and `Bug`. Do not fail or silently create a `ready-for-agent` label — apply an existing label when helpful and skip triage labels unless the user asks to create them.
- **Close / complete**: Post any closing resolution comment first, then move the issue state to `state: { type: "completed" }` (or `"canceled"` when ruling out of scope) via `UpdateIssue` or `set_issue_state`.

## Pull requests as a triage surface

**PRs as a request surface: no.** External PR triage is disabled; PRs follow `.agents/skills/push/SKILL.md`.

## When a skill says "publish to the issue tracker"

Create the Linear issue(s) in team `JON` using `CreateIssue` (in blocker-first order for `/to-tickets` so `parent` and `isBlockedBy` UUIDs wire natively), then return each `JON-<id>` key and URL.

## When a skill says "fetch the relevant ticket"

Read the `JON-<id>` issue via `read_issue` or `RetrieveEntities`, including its full description, comments, parent/sub-issues, and blocking relations.

## Wayfinding operations

Used by `/wayfinder`. The **map** is a single parent Linear issue in team `JON`; its **tickets** are Linear sub-issues.

- **Labels**: Check `ListIssueLabels` first. If `wayfinder:map`, `wayfinder:research`, `wayfinder:prototype`, `wayfinder:grilling`, or `wayfinder:task` do not exist yet, confirm with the user before creating them via `CreateIssueLabel`.
- **Map**: One Linear issue in team `JON` labelled `wayfinder:map`, holding the `Destination`, `Notes`, `Decisions so far`, `Not yet specified`, and `Out of scope` sections.
- **Child ticket**: Created with `parent: { id: "<map-uuid>" }` and its `wayfinder:<type>` label (`research`, `prototype`, `grilling`, or `task`), without triage labels.
- **Blocking**: Wired via Linear native `isBlockedBy` relations in a second pass once child UUIDs exist.
- **Frontier query**: Retrieve the map's child issues (including state, assignee, and blocking relations) and take open (`triage` / `backlog` / `unstarted` / `started`), unassigned sub-issues whose `isBlockedBy` issues are all `completed` or `canceled`, in map order.
- **Claim**: Resolve the current user via `GetCurrentUser` and assign the ticket via `UpdateIssue` (`assignee: { id: "<user-uuid>" }`) before doing work.
- **Resolve**: Post the answer via `PostComment`, update the ticket state to `completed` (or `canceled` if ruled out of scope), and update the map's `## Decisions so far` (or `## Out of scope`) section with a one-line gist and link.
