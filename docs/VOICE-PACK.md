# Voice Pack (fork addition)

Original work for this fork, drawing on the architecture of open-source voice agents and on the design
language of open UI libraries. No third-party code is bundled; the dependencies are unchanged.

## What it adds

| Feature | Where | What it does |
|---|---|---|
| Wake word | Details › Voice › **Wake word** / **Wake phrase** | While the link is running with the microphone, the phone's own speech recognition listens for the phrase (default "hey muse"). Saying it starts a turn exactly like tapping Talk. |
| Hands-free chat | Details › Voice › **Hands-free chat** | After Muse finishes answering, MuseDive listens again without a press. A quiet room (nothing heard) ends the conversation. |
| Voice speed | Details › Voice › **Voice speed** | 0.8×, 1×, 1.25×, 1.5× reading speed for Muse's replies. |
| Bordered cards, switch rows, segmented tabs, input fields, badges, list rows | `ui/theme/Shadcn.kt`, Details | shadcn/ui-style hairline cards and muted captions, Radix-style switch rows with Switch semantics, segmented tabs, Ionic/Paper-style list rows. |

## How the wake word works

1. `core/voice/WakeWord.kt` (pure Kotlin, no Android imports) finds the phrase in a recognition result:
   exact substring first (works for Japanese, which has no spaces between words), then a tolerant word
   match that allows one misheard letter in a word of four or more letters ("hey mouse" → "hey muse").
   The phrase must start a word: "they mused" does not wake it. The rest of the sentence is returned.
2. `talk/WakeListener.kt` wraps Android `SpeechRecognizer` in a restart loop (recognition ends after a
   result or a few seconds of silence) and sleeps while a turn or a reply owns the audio, because the
   recorder and the recognizer cannot share the microphone.
3. `link/MuseLinkService.kt` starts the listener only when all of these hold: wake word on, consent
   accepted, link ready, microphone held, not paused, no turn in progress, nothing being spoken.
4. `talk/TalkController.kt` runs hands-free follow-ups: after an answer is spoken to the end, it starts
   the next listen; a silent listen ends the loop. A press during speech interrupts it, as before.

## Cost

Wake word and hands-free keep the microphone busy between turns, so battery drains faster. Both are off
by default and can be turned off at any time in Details › Voice.

## Inspirations (no code copied)

Voice agents: `pipecat-ai/pipecat`, `livekit/agents`, `vocode/vocode`, `bolna-ai/bolna`,
`oxylabs/web-api-mcp`, `speechbrain/speechbrain`, `k2-fsa/sherpa-onnx`, `dograh-hq/dograh`,
`ufal/whisper_streaming`, `AgoraIO-Community`.

UI/UX: `shadcn-ui/ui`, `penpot/penpot`, `saadeghi/daisyui`, `radix-ui/primitives`,
`mantinedev/mantine`, `mui/material-ui`, `chakra-ui/chakra-ui`, `ionic-team/ionic-framework`,
`flutter/flutter`, `callstack/react-native-paper`.
