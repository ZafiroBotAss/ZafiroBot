# Handoff for local Claude Code (2026-12-24)

Work done in the cloud while the laptop was off. Branch: `claude/project-thread-gsxvzn` (from `main` @ `686fc22`). Not merged, no version bump, no release: those wait for the owner's yes.

## Commits

1. `83510c4` WhatsApp by voice never presses Send
   - `voice/PhoneActions.kt`: removed `pressSendInWhatsApp()`, `SEND_LABELS`, `SEND_WAIT_MS`, `POLL_MS` and the "Mensaje enviado" result. With a number it opens the chat with the text (wa.me link); without a number it still types via accessibility with `confirmedSend = false`. Both reply "preparado… Pulsa enviar".
   - `system/SystemBridge.kt` `sendMessageViaApp`: returns `READY_TO_SEND` without clicking Send when the package is WhatsApp, even if `confirmedSend = true` (defense in depth).
   - New `system/WhatsAppSendPolicy.kt` + `test/.../system/WhatsAppSendPolicyTest.kt` (policy + source checks that fail if the Send press comes back).
2. `e8bd439` Cloud TTS privacy for replies built from phone data
   - Bug: `speaksPrivateText()` returns false for `VoiceCommand.Reply`, so an AI reply built from `PhoneSnapshot` data (`personal = true`) was spoken by cloud voices even with "Contenido privado en la nube" off.
   - `voice/VoiceController.kt`: new `replyUsedPrivateData` (set in `askAi` from `data.personal`, notes marks, or a private turn still in `VoiceMemory`) and `privateTurnInMemory` (reset on `closeSession()` and when memory expires). `finish()` now speaks with `VoicePrivacy.speakPrivately(...)`.
   - New `voice/VoicePrivacy.kt` + `test/.../voice/VoicePrivacyTest.kt`.
3. `db0bdc9` docs
   - New `docs/MAPA-FUNCIONES.md`: feature map (done / half-done / pending / waiting) with a 12-step "what next" order. Check it before proposing ideas.
   - `docs/ESTADO.md`: voice WhatsApp row, the cloud-voice limit (4.3) and the WhatsApp plan row (4.2) updated.

## Not verified

- The cloud session has no Android SDK: nothing was compiled locally. GitHub Actions (`build.yml`, runs on every branch push) is the check; see its result on the branch.
- Untested on the phone: (a) "mándale … por WhatsApp" opens the chat with the text and does not press Send, with and without accessibility; (b) with cloud voices on and "Contenido privado en la nube" off, "¿qué pendientes tengo?" is read by the phone voice, while a general question ("capital de Francia") can still use the cloud voice.
- No new user-visible strings were added, so `lang/*.json` was not touched.

## Still open (owner decision, see MAPA step 1 and `docs/MEJORAS-WHATSAPP.md` step 1)

Other WhatsApp send paths remain: notification quick reply (`WhatsAppController.send()`), the chat card send (`WhatsAppCard.kt`), bridge `whatsapp_mensaje` (`BridgeRequest.kt`), and WhatsApp is not BLOCKED in `AllowedAppsPolicy` (app control could still tap Send after a confirmation). Ask the owner before closing them.
