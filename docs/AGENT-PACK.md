# Agent pack — features extracted from phone-agent projects found on Bilibili

While looking for phone-control AI agents on Bilibili, four open-source Android agent projects came up in the
videos. Their repositories were cloned and read (source, docs, strings) and three of their ideas were rebuilt for
MuseDive as original Kotlin. No third-party code is bundled: the licences are GPL-3.0 (DeftHand), AGPL-3.0
(RikkaHub Agent·Pure), Apache-2.0 (Open-AutoGLM, mobile-agent) and code was not copied.

| Source | What was taken | Where it lives in MuseDive |
| --- | --- | --- |
| [mobile-agent](https://github.com/KYRIE66nb/mobile-agent) — "safety gate" with allow / confirm / block verdicts; [Open-AutoGLM](https://github.com/zai-org/Open-AutoGLM) — `confirmation_callback` for sensitive actions | **Action guard**: a tap whose label, or text that would be typed, contains a guarded word (pay, buy, order, delete … in English, Japanese and Hindi) waits for the owner's Allow or Deny. | `core/command/ActionGuard.kt`, `link/ApprovalGate.kt`, `PhoneDispatcher.guarded`, dialog in `MainActivity`, Details › Action guard |
| [rikkahub-agent-pure](https://github.com/wuyhong715/rikkahub-agent-pure) — usage ledger and statistics page, metadata only | **Command ledger**: the Details trace gets a one-line summary — last N actions, ok / failed, average duration, most used command. Only command names, outcome codes and times are counted. | `core/command/CommandStats.kt`, Details › Commands |
| [DeftHand](https://github.com/Joker-x-dev/DeftHand) — one-tap replay of saved actions | **Quick actions**: Home, Back and Scroll down run on the phone through the same dispatcher and owner rules as Muse's commands, without a voice turn. | `MuseLinkService.quick`, Home screen card |

All reads stay metadata-only: the guard shows the label text only in the local Allow/Deny dialog and stores
nothing; the refused command's error is the generic "not approved by the owner", so screen text never reaches
the trace.

## Guard behaviour

- Off by default (Details › Action guard). Guard words are editable (comma separated).
- The check covers `phone.tap` labels and `phone.type` text — nothing else, not plans or other commands.
- While Muse works, a guarded action pauses up to 45 seconds for the answer. Pausing, stopping or losing the
  link cancels the question. No answer counts as Deny.
- Resuming after a refusal is up to Muse: the result error is "not approved by the owner".
