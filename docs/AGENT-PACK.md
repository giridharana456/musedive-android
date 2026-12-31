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

## Pack 2 — chat bubble over other apps, stop on lock

Two more phone-agent repos surfaced by the same Bilibili search were cloned and read:
[BigBirdUI](https://github.com/zhang3c3c33c/BigBirdUI) (GPL-3.0) and
[Aries-AI](https://github.com/ZG0704666/Aries-AI) (AGPL-3.0). Again only ideas were reused — original Kotlin, no code.

| Source | What was taken | Where it lives in MuseDive |
| --- | --- | --- |
| BigBirdUI — "switch to another app, AI keeps working in the background; tap Stop or 'I'll take over'"; DeftHand — progress island | **Floating chat bubble**: an accessibility overlay (same window type as the avatar) showing Muse's last exchange and live status while the owner is in another app. Collapsed it is a 54 dp round bubble with a status dot; tap it to open a card with what you said, Muse's reply, how many steps the job has run, and one-tap buttons: Talk (or Interject while Muse works), Stop, Stop voice, and Allow / Deny when a guarded action is waiting. Drag it anywhere, tap the card to open the app; answer cards stay 10 seconds. | `a11y/MuseChatBubble.kt`, started by `PilotAccessibilityService`, Details › Chat bubble over other apps |
| BigBirdUI — "locking the screen stops the task" | **Stop when the phone locks**: ACTION_SCREEN_OFF stops running commands and closes the work notice, so a task never keeps tapping behind a locked screen. | `MuseLinkService` lock receiver, Details › Stop when the phone locks |

The bubble reads only `AppStatus` (heard text, reply, step count, approval summary) and never the screen. Aries-AI's
virtual-display and screenshot-cache ideas need Shizuku/virtual screens and were not applicable.

## Pack 2.1 — elapsed time in the bubble

DSH Mobile (the DeepSeek Harness port shown on Bilibili) keeps a floating card with the conversation and elapsed
time while an agent works. The MuseDive chat bubble now shows the same: while Muse works the status line reads
"Working · N steps · 0:12" and ticks once a second, so the owner can see at a glance how long the job has run
from another app. Original Kotlin; no code reused.

## Pack 3 — task-wide allow and edge-hugging bubble

Ideas read from the Bilibili phone-agent roundup (Mika 0.1.57: "allow the same action once for the whole task";
DSH-Mobile / DSH-Go: floating card that sticks to the screen edge and a progress island).

- **Allow all this task** (Mika): the guard dialog and the floating bubble get a second yes — Allow all. Guarded
  taps and text then run without asking until the task ends; Stop, Pause, lock, disconnect or a new task forgets it.
  `ApprovalGate.answerAll()/resetTask()`, unit test `ApprovalGateTest`.
- **Edge-hugging bubble** (DSH-Mobile): after a drag the chat bubble slides to the nearer side and stays there.
