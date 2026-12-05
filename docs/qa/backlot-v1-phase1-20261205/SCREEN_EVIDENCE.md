# Backlot V1 Phase 1 screenshot evidence

**OBSERVED** 284 raw Android PNG screenshots from the signed #519 Lab APK and isolated offline guest sessions. The archive accompanies the audit report. For example, the ID `02-creator/70-publication-history` corresponds to `screens/02-creator/70-publication-history.png` inside the bundle. Select the matching journey folder to view full-resolution captures.

The main AVD ran Android 16 API 36 with a default 1080 × 2400 px, 420 dpi phone viewport. Layout checks used overrides for 840 × 1800 px at 420 dpi and 2× text, 1600 × 2560 px at 240 dpi, and 1800 × 1200 px at 240 dpi. Rows marked Clean rerun came from a second fresh AVD forced to the main phone geometry. Dimensions are in pixels. Capture times are in IST.

Raw pixels and SHA-256 values were checked against each original capture. The package contains synthetic records, Android system surfaces and file identifiers scoped to the disposable guests. Duplicate and incomplete frames were omitted where a stable view carries the evidence. The [baseline](BASELINE.md) records source and APK provenance. The [screen inventory](SCREEN_INVENTORY.md) maps routes, actions and coverage gaps.

## First launch and returning guest

Folder `screens/01-first-run/` · 16 captures.

| File | Device | Pixels | Capture time IST | SHA-256 |
| --- | --- | --- | --- | --- |
| `01-launch-splash.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:44:03 | `8e50c55f15bb4c532b4269a3315c793cc951d1daa4674e9e23f6dbcaccaf9601` |
| `02-account-choice.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:44:15 | `5c4df0ca6d14cc2e582b23c948382c2dbbd657343da0094cdc74d48f46ff57e2` |
| `03-create-account.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:44:33 | `e2e2aa858f5ff25d74212d816b0a4aba9959b70555b5ec4d589f0faf5e4a14da` |
| `04-sign-in.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:44:36 | `6452114801547bc97fe700818e4fb610a3399b77830f6f6e3d461af329d1eeda` |
| `05-companion.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:44:41 | `c90471155a1ed32dbb9105d9299fdbc99b7f1b88986deccc49d58d936a146bec` |
| `06-creator-type.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:44:58 | `d32cff1add590f10de2e583269041c02abbcae2cc96800d50e79072933db8d0a` |
| `07-platforms.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:45:14 | `b825707ef54c7d04ae44c4333425d48c376a5f0e067057ee9af3482414425ad7` |
| `08-workflow.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:45:25 | `00e597f2dfa00688b462e46eda581aa316869cfb89c925a1952f2a482ed5608b` |
| `09-goals.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:45:42 | `bcfa3b49665fe0309e08e7ab79d852fce4bb38b859fbc391ead384350870e549` |
| `10-reminders-setup.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:45:50 | `dfd09a4de9c1e97ad2c4257bdac355a8531eb0cae8de76586cff915b8033aef8` |
| `11-notification-setup-return.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:46:03 | `3ef7c7f831ac8b0ee5845dd51b55ce86ccdb6121217aa924c7a53aff922c030f` |
| `12-creator-handoff.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:46:20 | `a7e25ec6faa05f3d0aa988cd7bcd942bfe1d35b0eb690ea1fd9ecd3f49a2031a` |
| `13-returning-splash.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:46:42 | `b23481d9e7230ffb4c639ac896edacfb7cd13691de4369e15427ccec0cc6a89e` |
| `14-clean-notification-prompt.png` | Clean rerun | 1080 × 2400 | 2026-12-05 18:47:28 | `5d01bb13beef110d5f25ec07a886bcce74d4a2837bf1beebd0bf05709e2f6fb6` |
| `15-first-empty-home.png` | Clean rerun | 1080 × 2400 | 2026-12-05 18:47:57 | `ec085dbf14148849ffe8f7e2aab6774f3fae93782ca601f4515bd68cb5615fd6` |
| `16-returning-empty-home.png` | Clean rerun | 1080 × 2400 | 2026-12-05 18:48:10 | `eca39b8bf06daed5bee15d10a5ec6248819c7d92405f8fdbd005a133ce1b6893` |

## Creator capture, project and workspace

Folder `screens/02-creator/` · 123 captures.

| File | Device | Pixels | Capture time IST | SHA-256 |
| --- | --- | --- | --- | --- |
| `01-ideas-empty.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:46:47 | `d2144cdbd6359f4c2fb787f8dc33add774f868210cc632cc176421f1381927e9` |
| `02-idea-capture.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:46:59 | `bda53e5fa12f9cc2b6c47d6e805e07f82ad9d529cb8dcc00897dce2a52aebd7a` |
| `03-idea-focused-hardware-input.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:47:13 | `4ce327efa696a08324ac54e00e8da43f40a13abe50d790de004d207fe1a9a714` |
| `04-idea-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:47:24 | `66fdd53f9ceacc298af3208ae4a2eb1f9a6fd79ed9b78acc84679aa69299598f` |
| `05-idea-detail.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:47:46 | `997604e1d4888e059edd44002fbb8dbb3b6678dacb781c09e3301e958b97e8fb` |
| `06-idea-notes.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:47:59 | `78baa36a787b149474e40cf05f409acd5ba8e268e64953002bc916ea134f1add` |
| `07-idea-to-project.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:48:22 | `d0eb3edd6df342e3fce05b8001ec8763f0dca091de22f4122d3e2b21859fad2e` |
| `08-deadline-picker.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:48:38 | `7861e5f752c691e18bae82948a1100f7e5417a273e7ef40b9835f568b8f3a41e` |
| `09-linked-project-expanded.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:48:51 | `e57c94710e172d61b9b9ed9472e6e7fc7ae7fa40c1b884f9e6a598d401daaff3` |
| `10-project-collapsed.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:49:04 | `a69410d78dd8f4401fcd95baf8bcecccbad84aad31004764c9d96c578b350690` |
| `11-project-stage-list.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:49:16 | `2ea25222171afc5a009375355df89a4873307e22efa815569d66561b734f88ac` |
| `12-project-started.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:49:31 | `28aa6fdac31677ac4cf07d6ff7f771c35467a2b424696fcf0858c5a9598f1929` |
| `13-workspace-hub.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:49:41 | `39a487188b54f7eeda37828e0bfb80687e22b22c787ea382ff92ab4c9acc1e84` |
| `14-creative-brief.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:49:55 | `60992f2e5426d3d297b3f09dd09f819775bf2fd4e046722c619198ede107315a` |
| `15-brief-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:50:06 | `ed1137ac70f8ec16a868a05ea9dfe32d774b2fa338a788e8974d2ef27813c5df` |
| `16-brief-filled.png` | Main AVD | 1080 × 2400 | 2026-12-05 13:50:32 | `423ca174efed89f59c6733aafe24fdc2b85bc3596ae22700d370b5c343f0c960` |
| `17-research-empty.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:10:40 | `177b17101701936272e25031fdd124201b2434bfe8c2d76bacad4b034427e4c6` |
| `18-research-entry.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:11:08 | `90827c2bf4a5defcfff91ed6434fc81d2aa50f58563c593edc61bb054bb324a2` |
| `19-research-keyboard.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:11:29 | `0219a19390ca3ec0bddd980e4edb1137d88050f087167c1e38a11bb84b39ee75` |
| `20-research-filled.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:11:30 | `8865cbfb8fdb3f59284186f421d71f9cd63c0704b1740ac084436bb13dfe9dc2` |
| `21-plan-assets.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:11:31 | `9644ba822668db74702bd9763222c0638399aff0750c65748f522d878e6c4531` |
| `23-asset-downloads-transition.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:12:23 | `96f843fa533d8d4904b3df1ad2960c792219e9bd26600c7f41e25b2741069ef5` |
| `24-asset-linked.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:12:37 | `6613bd35a903682718376640309b97d0d7c1a48aeae118d5ffe595b1ec0c4a21` |
| `25-plan-tasks.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:12:39 | `527010625e5ebe8a7a7242e8d4fe8a1eb804d4d95bcfdfc31b2e8278dacaef74` |
| `26-checklist-added.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:13:14 | `91c22b21093a40c9616000d1f68f2b05290d4c11a22deb0b4d5456fb32c378a9` |
| `27-plan-outputs.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:13:15 | `6aac576d0bce895862251a70b04d741525191530b775a66675ee1b3f721697de` |
| `28-output-preparation.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:13:28 | `6dfe1b58f2d308cd6bb59571ae5c4d551535345557eb2c34bcf3932cd6c3046c` |
| `29-deliverable-details.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:13:40 | `a53a5d173edf8ee14b031dc538eece99273741677cfec616584f8e1036e58493` |
| `30-script-studio.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:13:41 | `6f55b31f402402f3576c194be5a88a2fbed61b173a9091538fe49eb0e3ef3349` |
| `31-script-hook.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:14:11 | `a7965d4b889e9141f50073d249a3fd94acba08fbd7134741e1dd05c745be6aea` |
| `32-publish-first-entry.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:14:49 | `9a9af816f7bd1bf538bcd869c8e6715c6931ed8d8cf78ac733ee3d95e7a2380e` |
| `33-workspace-back-confirmation.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:15:13 | `78c845802e59458cbdf6f2543fef14d88f2ac90b132b93b110c287677c64d469` |
| `34-script-beat-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:15:44 | `cd726848c3c0396c7aec39f25b796c41a8adc2aca06c8723bf907395a78f46fe` |
| `35-beat-fields.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:15:58 | `84217ca1f2cea2221d1a8cb0fe48791d7a1944266c456bde1f4e49d9d2e94453` |
| `36-script-narration.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:16:19 | `ea252b76a7dfd9a64cbdaecd932a99600c76ad769adefed34add3db034c58452` |
| `37-script-ready-beat.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:16:41 | `1316486da0cabec43852ade3d2b0c2987a867703ff0f4152421dd88ee103c459` |
| `38-narration-preview.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:16:55 | `bd1d92e236224dc7c20ac122fca1361d11f54c272186c7bc27c93c6c871b87f0` |
| `39-stage-desk.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:16:59 | `71c0cc56c5b1f7618bf390d4622be690b6a17a9c8aa19b5dac31ded2aa0d9a36` |
| `40-stage-evidence-controls.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:17:23 | `7721931f5e4b413bae705073f828cb5f181f114af02204997404de7847c964bd` |
| `41-stage-review.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:17:45 | `15b18529c2282b2a779ee99793242dcfc3a3ed78365984ec8ae9909a16336688` |
| `42-stage-review-bottom.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:18:05 | `021fdfdad3b930f64ceadb212c0c2f238322f51b79ce4692ec91dad428d65310` |
| `43-stage-decision-and-save.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:18:20 | `448eeebdc0c999aaf674358abbd87338b2829c3af8e7391e0f1bd13ae5adebaa` |
| `44-stage-work-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:18:24 | `db6a2e0d8b62bcd356d7a81e55d4d80c4f7ace0dfb25861b03514808c5640bf6` |
| `45-stage-back-projects.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:18:38 | `a4417150ada332a557f49fb936326513a9108f72b9d41068c30a47b33e320c99` |
| `46-stage-approval.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:18:50 | `cded7f53fb70eee277ff08419a6510345be54dcd6f1dcd9463ffaf1d98a51676` |
| `47-research-stage-current.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:19:17 | `8ff5d456ff84c5db72a12e37ee3ff736ad8e6624fbdac84ba8c4f6ef7972f3dc` |
| `48-work-on-research.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:20:04 | `6ff93b019c71e69e909b1c1979d8ddc584b2b6cbb434d730e0acc0427208100b` |
| `49-record-stage.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:26:25 | `a40bd3445d77037b109a5599994c80f5b58e494193ae29f82ca7fa18b689f45c` |
| `50-thumbnail-opens-publish.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:27:49 | `9653045edd1958983c3bf68457c2dad259bdba0b1cf509f158c032b60be87eed` |
| `51-use-script-title.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:28:03 | `f753856eca35ca632488ef0e36bd6b764d909305b966f700d12492d0c4fdcd6e` |
| `52-publish-details.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:28:21 | `385dd997c32ce018f5a347ea9bb416904c42160879077a39fa6e0bac4dcbcaa9` |
| `53-publish-readiness-gates.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:28:42 | `e4ab9b259506e483d347f2a6845c299517829434fd8cb420d5503cda825273ae` |
| `54-publish-checklist.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:29:02 | `65094ac67d20de993e91ed2f338ca0209922c4fe32311eb1fe0a7b60baf0567c` |
| `55-publish-gate-disabled.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:29:20 | `e27e238e443c5c85f68d8043ef8ab49991e38cf73dee1bb3971c8472704fc0c6` |
| `56-publication-ready.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:29:36 | `3cad9bc4dbd8e30ca2fe46ba250a21e2a251acbc452fe76cf1f2f3b370f2228d` |
| `57-workspace-tools.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:29:38 | `fa6aea97ce90e345456c7eeb2e04a0da185cef163a940c6d406af9e9d026300a` |
| `58-creative-board.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:29:54 | `3f9ac2ee200aa9350e523a734f310e73cc84763bf21cfccd25171a1de0e087c6` |
| `59-output-craft.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:30:01 | `0da84a6449379f7c6bf2e3c0d0fe8c9f1ba964e1614fcf28e9a4789f490cb999` |
| `60-output-cut-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:30:18 | `39092494f901cf16afa878ba66b2d2f700d65e78f31420f3fd98a828fed3e21f` |
| `61-cut-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:30:38 | `2068eddc1200af5ffc82b8c5747f7e00612deb0bb73e1515b611789a2787aa59` |
| `62-cut-in-review.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:30:52 | `9853f549f2d10de4c1535d9a4a54f54b4b29e2dc5902abc0e17e766581da104e` |
| `63-cut-approved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:31:05 | `213dca0439ab6887e49dc3749343f808825af6b746b3ce00ddea61b9d22bd6a5` |
| `64-populated-home.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:31:49 | `6de64c78ef2b08ba8d52e31cda5ba4923d0c67aae785ac3b3fcacc3c8075a3d4` |
| `65-resume-to-publish.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:32:09 | `45ff9a80730db5739c115154bf2ac5c6c7dd7f15fc47d61d5ecacde396265e75` |
| `66-publication-dialog.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:32:46 | `69d4994bb68df957ae01d4978e4c1f291e870e67481dc3be11bee4afc5cc5091` |
| `67-publication-invalid-url.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:33:10 | `839855a85efbd77e9a9a5b9980a3f4badcfb6d70dd4c20222c6b5374a29247bb` |
| `68-publication-validation.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:33:29 | `ec1453a533f48fbba9f2e753fce7b74c0fb6a72ad604698069ef829a66b41ac9` |
| `69-publication-recorded.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:33:59 | `3a26e75ef35fe4ccf91b08be8cf0adbd489878f7d6c3a6f8a4ced641033a780e` |
| `70-publication-history.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:34:15 | `6e59842f764f3e2da72c8eaa171bf0f978709acbe930001bb95b7f11d9013847` |
| `71-output-learning.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:34:20 | `8fd0d0cdcd28c0fb4c70f8a074f98c9be2de246b19813ebb6ad5dfb0a3a4e317` |
| `72-learning-fields.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:34:44 | `70f02a1b0d4163bda59a7586afac6c54c300b9c57b3e76574f249b4a0038ca51` |
| `73-learning-recorded.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:35:10 | `7c20afaccce76de3b52d5d057da7f56727e81425f8d9c1e4c0cb3ae63f95c7f5` |
| `74-learning-return.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:35:28 | `8d56b25a816e25630b9fbacbe27d0dc788f6cd898137c039c2016ce77e21c20b` |
| `75-blueprint.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:35:49 | `3a336126a27b6e44699de6e1f365490f9ae0136e05b4059cac470c95d6c4eb33` |
| `76-recorded-vs-stage.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:36:40 | `8f40e913cb9b06f69607ac6bc746115d7258d0bac248dff084df382d009a01f0` |
| `77-workflow-completed.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:37:39 | `976bd9008164d324771f83cf0a9fd19e8a6724766d48306777fdffcc875dc123` |
| `78-quick-project.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:37:40 | `5c36c8f26b493c24fbff2100793052e937c07a6f188a34c1974cfd4c6a6af428` |
| `79-quick-project-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:38:11 | `6c1dfff055b4452ce7c0eabac4019bdfcbdcf842eeba74cd1335cead33d7da4f` |
| `80-quick-create-return.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:38:51 | `22ca52ee660dd3ba18fb3844e309adad0a062a0c38e15f6209f9331f36f0b1b0` |
| `81-idea-linked-card.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:39:08 | `87060b7299a6897bd24b2834854537651cf6a7ad775385f9d9c0b8a59343e7f7` |
| `82-ideas-populated.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:40:05 | `bc4b63279f51e45186de1a95b8e223ef78b8bbd2a9ef9bb7949bf31b51c4b866` |
| `83-idea-search-match.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:40:27 | `b0bb15fbd7a1c31a84b34381f278793b17b1c139df5a6edb11b7028f81606e01` |
| `84-idea-search-empty.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:40:49 | `ef6506c1cd0d8603f6e9706c4e3c211aa9359d9e1cea6d19731376e2d1836792` |
| `85-recently-deleted-empty.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:40:50 | `2b398e6636bb938d31e7decc3fbeef6f4a1aeda23d8abefba186e0461dd2339c` |
| `86-voice-record-entry.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:41:09 | `8f064e0424ed3af390559c989139c4ac5d04d53b0fe6c71cb47458bfbdc5422f` |
| `88-microphone-denied.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:41:40 | `b11da03c75d4478c64ecd77d08642782578b8d7d263564cbe2bb1cc5be0000d0` |
| `89-speech-entry.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:41:42 | `2ff044a0b40c378d3a241c5be614ad8f31a60f24b25c38ec3701fdab0db4f592` |
| `90-wizard-name.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:47:41 | `fb18d5c9d7913bc2fc4410064ceb919afb491d4927d5dcff0a2d2485dbc2538c` |
| `91-wizard-type.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:47:48 | `c907186feba153b787f143f70eb3b7f736e4db4b2e1e81be7c8018acd51c7671` |
| `92-wizard-platform.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:48:10 | `90eb86ffc383f03be478bf0891f8c10fe0b8dc49106f3013fdb9cfa0cd27d8d3` |
| `93-wizard-format.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:48:29 | `be6ca27bab5f5f2eef889b27530192aecd83c17e005b91f75421ace5986faac3` |
| `94-wizard-deadline.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:48:35 | `89db80471ffc5bef2d48fa573c5f801667a4240af2d1e3dbbcf99b7fd35943f4` |
| `95-wizard-support.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:48:38 | `2dc94b1b1815ab5d4246d71070dae524edf85593ad50294fd807b3e73294f89c` |
| `96-wizard-review.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:48:57 | `9de53df301abdfcfe1592cf8dffbfaf460f7c62c34e2300c34cf83726220264e` |
| `97-wizard-close.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:48:58 | `c41b9a26edba3512bce490f76216183b931a4fb41d2df1323583fac4f7762817` |
| `98-idea-trash-confirm.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:30:56 | `9e9779402288539fcc5a97ecf884e5cf8d86a11fd26778d36f263c013d65e15e` |
| `99-idea-trash-populated.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:31:09 | `bcc1a666d581a9efaf7a2790c555db9c3e6acc3093f85cf1a25ddca95accb546` |
| `100-idea-restored.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:31:28 | `83ce36be7d35027708d8ec6948df459195082e1c57b31d24c1550f4c0288fbe0` |
| `101-unsaved-draft-before-stop.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:31:34 | `25876f8ac0ef6783a4c5c9eb517cfb9bab0413058fa2143c41038a39dc38bafe` |
| `103-draft-reopened-empty.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:32:05 | `9b6fddaf14560b73a5bbf8ac941e78a0ef857e66e5b2b10f0c9969a3330161d4` |
| `104-projects-list.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:39:40 | `c600b745d764b1b595cf75f9a3af1104d5d5202af64494f5f55a42d9acb43ab0` |
| `105-edit-project.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:40:08 | `fe3eacc93116d30299ab00e2af26b3f4c40aa879c64b05f61a7b6fe8af3d84b7` |
| `106-project-selection.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:40:13 | `b6f3be20e0534b62b83be806b5fd4222d321ded2b0888f8c386ae48bc9f88a88` |
| `107-project-delete-confirm.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:40:31 | `048cc2d655077922ba071ea465a97b4a3780cdb292be2c50418a2b349999543d` |
| `108-project-archive-enabled.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:40:36 | `e3a8abeaaa093534cbe04571df262f1935f10f2b02563ad634726faf3ffdc087` |
| `109-clean-empty-projects.png` | Clean rerun | 1080 × 2400 | 2026-12-05 18:51:00 | `7f6c33e5097d125dd4ec6cb8b5ad1ad490c3d4ffa26111488d35a6a6b42e48e9` |
| `110-clean-microphone-prompt.png` | Clean rerun | 1080 × 2400 | 2026-12-05 18:51:24 | `209f0fb7b658ca64d3f4faaa6823030e75b4a7b24d3b8ec7f7a24afdb83fbab6` |
| `advanced-edit.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:27:05 | `59a73975acd10ed7a70d47b0ec4b1a447c023b1d3c163ee91f745090a87c4758` |
| `advanced-promote.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:37:32 | `5de58785bc88eabfa4c2cf94350cebf191ad489cb3dba004a68537f6b15cde70` |
| `advanced-publish.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:36:47 | `d346d8b9bfcabe52ae0e375aa0519a3d1d4ec59bba652d4bf7efbedc15bf9d6a` |
| `advanced-record.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:26:57 | `ae501c7a2e3921e83969196a8e4e6d5bef9cd28c9e42edaa15c3d3538636cde1` |
| `advanced-research.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:20:49 | `b3ecbbbca9c56f3712502cee547259d3580e79ac53f1660c3d9e151bf1c26b17` |
| `advanced-script.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:20:57 | `6bd60216df62fc430027b152bc7c0a519c5ceb0fcea765f071253089c53fb9d7` |
| `advanced-thumbnail.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:31:30 | `428038d9582628051deef7b3fe985ba32861c7c29590a15cc8dcdcd5d28e6815` |
| `advanced-upload.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:31:43 | `168f061ebdaa1e717ea67f560b134ba07e0d7fc8b5c07a316da8d0bb2ac75105` |
| `approval-edit.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:27:03 | `77efa4ef551d5485241e56f676e77ba14cd96a878058cb1cfb07078cfcd2341b` |
| `approval-promote.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:37:15 | `8ec5fa8549d8f0fe417e39117ac4f70d486cc51b615fdc38b0dae4970e247e95` |
| `approval-publish.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:36:46 | `dcab1ba341701a294755171f1c39482255bdc1069ece1d2b5410e18beebd5d7e` |
| `approval-record.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:26:55 | `67ef034379bee894fe5ac28efbce18d65c03dcb0590cf165fefd715825168ecf` |
| `approval-research.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:20:47 | `12a0e07e3e1079bdcf15e7c8ffa243fac1142dc15aa4abdcd3ab234a7cd715d4` |
| `approval-script.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:20:56 | `b847176ab7de0cc981ac2958363278e83ab937936e7aed0e3c3ca5b91f07fa27` |
| `approval-thumbnail.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:31:29 | `1cf4734a2a2f76b533b28b38e12e98fdac80f6f69bef92874c64784b6b3c7478` |
| `approval-upload.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:31:41 | `c02982f1f116300de261283360f33ceedd54ace8137273cf649da50b70b0207b` |

## Home, planning, Insights and Spark

Folder `screens/03-home-planning-insights/` · 32 captures.

| File | Device | Pixels | Capture time IST | SHA-256 |
| --- | --- | --- | --- | --- |
| `01-home-menu.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:41:48 | `b75b2814037da7c8685240226ff1d1a934b1d3396abed61e0fdf00393ba61e1e` |
| `02-weekly-focus.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:42:07 | `b3c5db8a0aabc607cd952e6028a4d4be7c9a3d5a09a5ef833706064d06070ae8` |
| `03-quick-actions.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:42:12 | `5b085b943bc1a7c6215c986ac7f24137127f5e15623a09992f80efe9aaf85dab` |
| `04-daily-brief.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:42:28 | `815665d795d828932b87386eec33aaeab7eb0f837e99daf4f91495cebb16eeae` |
| `05-home-due-tomorrow.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:42:33 | `c44f4b4735fb1f38a229a484e9bb09117fbbde2629afdbb31b9958093b369046` |
| `06-content-calendar.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:42:55 | `21949d51700a1a4c9180f94a997dfc3b36ebb0f80d81bb1fe1a101f445a7f760` |
| `07-calendar-week.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:43:12 | `8abd78e8046622c22ec4b337d1269521d9a959bd1aa6b62aef43674070b95e92` |
| `08-calendar-month.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:43:14 | `339fd7a82897813dce3a92b93b4670090d0c37ae100bc738d0b39267d4fd37bc` |
| `09-weekly-plan.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:43:24 | `684f67fe83596216588923fff42f482209961094c7f3abfdec894e24d0503f80` |
| `10-weekly-schedule-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:43:40 | `bea7c790c247b1d7224f66e2b0626009e5a62b526fce6efb7b6def12cf21cfb2` |
| `11-new-weekly-slot.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:43:54 | `b162b11ce4764aaa805af441f11506c5f08bec876578b5ab8147c6ee5f333585` |
| `12-weekly-slot-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:44:19 | `41157664d4a2eb33ec5a3839b9564d2a8d052ca4ba2e6a4ae1ab19763b57c7a6` |
| `14-returning-populated.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:45:05 | `e57d1b7e2046387d28ab8ffdda83c58da448c340115658ecfb27129086f0c8d5` |
| `15-focus-timer.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:45:22 | `b503c2cb23e4b4cfec46f2de1e5e68d08dfe6febce9841d11b9f21d34fa89427` |
| `16-automation.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:45:32 | `802077ea1663a7dbecb707f7cef1cf86f7cd4afa497b717a3117d9eb63ae594b` |
| `17-insights-disconnected.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:45:49 | `f361cb501d3d017d1f9a817ee37979cefd67410dd607e385af6c4651ae600afa` |
| `18-insights-connect-result.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:46:06 | `52efffc1f84042d5ef3575ed2a147a711359df965c14ee2a22cf45fee760ba32` |
| `19-progress-compact.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:46:14 | `0b98b41bc764ac72ab5d1970bd9e6ba0a2cc60beaaa4aa556056a5ef1a242704` |
| `20-progress-month.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:47:03 | `d75deb3b9b2f0f107addf9f82f88e88001f391d0cc5ee7a730293a5f21054139` |
| `21-progress-timeline.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:47:04 | `d67f08b7de98ad3806606f5e5e20ef23a37673ffd0ea1b81484c409fd3ea362b` |
| `22-activity-center.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:47:08 | `69c6a5738cf8b387795572b6af1889bb70b3a1b92fcd293bbc842cb9067de5ee` |
| `23-activity-all.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:47:22 | `a5ce90ff54cdb54eb0351e82a2b47beebb7aed31be6afb6421bf2c52f9880f31` |
| `24-activity-history.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:47:23 | `b2414d78b0a78260c1fc50fab619e138c358cbb4e699f1a3967f00300ee07576` |
| `26-spark-companion.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:49:20 | `7d4499fca38440ee6f22e628a1e01d5065dd01e40fe914426107c78327490c65` |
| `27-companion-explanation.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:49:40 | `0d20c96427f561de5d1ace69cc1ecff2eeeca0af358a7e11e9c20f42f2bbd707` |
| `28-companion-offline.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:49:45 | `c6fe99265d83930398a45b9b2c6020d43b1bab730fed32b79322514b3a90a5b1` |
| `29-companion-response.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:50:01 | `60d0f9da74defa642a13c9641c7c266cdba385e5f7cb7516a3d64b781d74b1c2` |
| `31-release-day.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:38:45 | `dbf6231fecf10fe14cf49addf6e53cfecbf76ae941b7a5e09d65e23f659cde90` |
| `32-focus-running.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:39:07 | `1f817af3a2fd66cc92ecf3bc22c5c04defcb714570b4dde3bdf1df56d1478f88` |
| `33-focus-paused.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:39:21 | `4e3f3d66e382e45b8164c291d0a710e4c733f175d0ec5b821d66138aed48fa70` |
| `34-focus-finished.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:39:23 | `5df2fd098ab56aa93bf32a44dd8cc841c2e933ff2a0e58e44e80df6ae7b7b616` |
| `35-home-gallery-open.png` | Clean rerun | 1080 × 2400 | 2026-12-05 18:52:25 | `95787e36cc345ca8ae428ca38d49b33ecd3bb312937615614ab53bbdbe247f11` |

## Personal OS and reminder delivery

Folder `screens/04-personal-reminders/` · 55 captures.

| File | Device | Pixels | Capture time IST | SHA-256 |
| --- | --- | --- | --- | --- |
| `01-reminder-hub.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:50:28 | `458a88859b98763fa178595387ddd52296b0da8b12aae5966e6ecea6e5203c06` |
| `02-creator-reminder-actions.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:50:43 | `5ff0ba2d736f79719a8260fba9d85f2365b862ab47af00b7999b5034f77e89e1` |
| `03-creator-reschedule.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:51:00 | `86c4c8ec53fc42aeacb87bca37c39d36aae35ed6964e2f8afe5b4b4cf8132cdf` |
| `04-creator-time-picker.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:51:15 | `24875cbf262d16e48fe795bb3fa7f4eec4b65c6ba164d4f4f78e35ffdb009a0e` |
| `05-creator-snoozed.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:51:17 | `b3daf44ad2d589f520520427f69d0360a590a9591a1116fa6616a5dca310a4f6` |
| `06-personal-my-day.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:51:18 | `b17ae7081b8207b2fc761201745cec4bc6935a3ce0081284df373559db326640` |
| `07-personal-reminder-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:51:36 | `bd0bfbbf07c35e8de483b385b8975face68ebe96c3db8821197b0b0decde65fd` |
| `08-personal-schedule.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:52:08 | `84c314b3269ef114a0981079c1714f3259cbc3c009fd75bb1ee09fbd66f47b93` |
| `09-personal-date-picker.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:52:27 | `c27369312b2e33751c403d942c411be0c41e83f2a3a6fe427e0174532a5e6eb0` |
| `10-personal-time-picker.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:52:35 | `2f6745e6078c952a887b010ca59cc602816f119866fd2be83427f2e4821d903a` |
| `11-personal-alert-style.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:53:00 | `f161996978f01439f7bf174f19dde8874aae5d58388744ed1486f7027f7364be` |
| `12-personal-voice-option.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:53:19 | `3c98add2a2eb4015bf5eb13d237b5d62df6a8b0203b740416ff32297022446d5` |
| `13-personal-alarm-option.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:53:21 | `e678ee2c8711b6e9df1d6b4311c4588d3ed0dabe589f83a47a443ac26b5504b0` |
| `14-sound-and-snooze.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:53:23 | `af2ef41c4e115e8e7b34688a7369f85b82d448071f32f25723b73fc4faf244c7` |
| `15-personal-review.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:53:25 | `46175faad725891d4d69f96eb5e6dcf022cc709ed08d23468409fe139747bc0c` |
| `16-routine-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:53:42 | `30f3e8a97746eae1f9063d157482dd4f62314f4421a42708fec174bd106f0f94` |
| `17-personal-settings.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:53:43 | `4fdf59b05bf45e18da3b10ca64a4026b3bfab57ea928f879cff866bdd9bfe24c` |
| `19-notification-prompt.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:54:11 | `a2812ca96b09189a262b36c3dc92d39a47219c7ac60e6151de264791243ff2d2` |
| `20-notification-granted.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:54:14 | `4547323de9e4529f36ecef58b718d4c01e9ba3511c49d3eda54d90de8d38431c` |
| `22-exact-alarm-granted.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:55:01 | `c99d6e09e9f184d9eb05b6b4baf594870e0b30de8ac2e1be2f4c3514bed789f2` |
| `23-groups-empty.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:55:05 | `140e0934384479158f5820e9b98e05831719ca38adbc2dd5514d362403acd5f2` |
| `24-group-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:55:18 | `014d220ffd5b3fd98c132f19fc5e410ee5a18265f56656f81b9fbbbdfba97d5c` |
| `25-group-created-detail.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:55:37 | `d9e177a0897d301744d544e27e9959144bb8fabd60a22a54ef4c3d9528632619` |
| `27-group-link-picker.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:55:55 | `ddf92676ad80146dfbd03960acd4ac9092e2a4d3eb54f3406546934ed4a378ed` |
| `28-group-linked.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:55:58 | `f1558f0c12b9bc6a28fd62b96d56024f7f760d23ff28498cce0fbff1e9bf2e7c` |
| `29-spaces-empty.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:56:14 | `65b0378567b5ce2ea4efaccd75b36125d1028b9b7aaee67fc89acfd8ccc8b914` |
| `30-space-create.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:56:27 | `b44a21c56ae96e45876bc44936e0a8180a65dfd1a3aa5451b9cfaa9fe3fb1852` |
| `31-space-detail.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:56:43 | `ff45cc99a486764af6c0cbd97afeb68af9f2fb4e5b6fc49f10517eea261d1cbd` |
| `32-space-progress-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:56:56 | `1f8bd4dbf33e85e464f311f0c6de36512d9cf4df5ff30026e579c317f2021659` |
| `33-space-progress-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:57:15 | `f8bceccb7d0c1fde0c63c03683e21e305b1b7df193a6dd4c2b1fb5f42195ae17` |
| `34-space-note-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:57:19 | `8cd0e45c4dc6fb630083bfbd4c56b23aea4f2d7ecabea1a9318d24e1c728ebf9` |
| `35-space-note-saved.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:57:39 | `2a06bea3189a04e7cbf35077f3b21aae655843bd9ab732d1e7a47796c9144aad` |
| `37-space-picker-ready.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:57:56 | `d8a222c6dae4dc61500861820319bb8d9020770df78881d02158de6df8e72aae` |
| `38-space-photo-details.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:57:57 | `a56e1d90b1a9145f73a9733743939ce60ad45b156897b88f00b4fc88d267f897` |
| `39-space-photo-and-history.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:58:18 | `9363debcb0f82d166bf7e608e147fb2d85af700ed76f4a05b4bdb1eebbfa3999` |
| `40-space-reminder-link.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:58:37 | `f46fdc934577abc2b01e7513ed39ba50aa612d67b850948ea281012edfe8548a` |
| `41-challenge-overview.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:59:09 | `d3d1e4b495b1ab6d167fb4ad45a5673fb141f240fbc6f7478e48c1a358d9fe84` |
| `42-challenge-editor.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:59:25 | `447c212bf3fe3f40a16b99e1de84337a772500a58c8b7dd7b55d0d9db3689454` |
| `43-challenge-created.png` | Main AVD | 1080 × 2400 | 2026-12-05 15:59:46 | `3457d4cf8ba06b2a4076fd646cb0a85097440bd1b4ef9a784edc6173ba731cd2` |
| `44-challenge-future-day.png` | Main AVD | 1080 × 2400 | 2026-12-05 16:00:02 | `2c1e18deb698861db14917fe0903b863cd7167b6977c9ec6c3aba8a227ad6d49` |
| `45-challenge-today-heads-up.png` | Main AVD | 1080 × 2400 | 2026-12-05 16:00:05 | `1639e5d93f8ceb5f59e381d98d59fb8537f04e48fadb902ea3b6fbf9f1e98b11` |
| `49-notification-group.png` | Main AVD | 1080 × 2400 | 2026-12-05 17:58:51 | `0470ca78138e42267b1bb3d1f18b354756744b77e800597c48f91edf68f0a65d` |
| `50-personal-notification-actions.png` | Main AVD | 1080 × 2400 | 2026-12-05 17:59:09 | `5c2f188844b1ececd948ae5bec56692c0e1d72240579b03f74b1765f2944e0b5` |
| `51-personal-done-tapped.png` | Main AVD | 1080 × 2400 | 2026-12-05 17:59:27 | `4b66577b50b837ca50e3381ff89962907516f598c1684c4a6d5e2bda0af84aab` |
| `52-creator-notification-actions.png` | Main AVD | 1080 × 2400 | 2026-12-05 17:59:29 | `9ee33218425098a22266ed921704538cc4bf8b2eafc46eca6319239ff0b2ca86` |
| `53-creator-snooze-tapped.png` | Main AVD | 1080 × 2400 | 2026-12-05 17:59:49 | `d6fc91643b3147bc31a8dbabfea5ab9bcd579138a205f47604dc462fc625b9cf` |
| `55-activity-populated.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:00:22 | `2cd0a62c1cd95eaf00976461385ddb57645a57155c94ffe1bad18db823033642` |
| `56-delivery-history.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:00:23 | `1b5ad8a4aaf0910e98ce53e94f0cea2b67150b424d9860d358898b95952e213f` |
| `57-activity-back-to-hub.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:01:24 | `1deea1e60410c25c071131a5703ad9c5dd430290be8f246d6278a2181fe7ed50` |
| `58-challenge-done-control.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:01:35 | `c051b3ff2d9c4804aafd1574d79c57e0bc0d83ad128e528bf016ee5f4af108ca` |
| `59-challenge-marked-done.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:01:51 | `a835b65d52f794d4e52a579bb639733225775b4a534a86855fcf3d5c4b094ac9` |
| `60-challenge-progress.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:02:09 | `7de68bcae42804a9a41d871f1422ab2725ebf2fbff6d9172f509608cd3b1ee6f` |
| `61-personal-returning.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:02:11 | `f40df6ae01eec8f6e53138ae8477359fdb677b95545843ac93ea14f71b6c33ef` |
| `62-groups-list.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:02:30 | `276af5fb417406e585aaf41ab808b748191bc6c45c3eb192629d26cba3c2fc38` |
| `63-group-progress.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:02:35 | `5038fbb064f5485a1f8255d43275fba179795a8d76424e4d0aea0e5481fc8afd` |

## Settings, privacy and recovery

Folder `screens/05-settings-privacy/` · 33 captures.

| File | Device | Pixels | Capture time IST | SHA-256 |
| --- | --- | --- | --- | --- |
| `01-settings.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:02:46 | `0a2c3d1c6f4bdfee660306d7241cfbe8cb1f55a6a2b48b59b884022ec530990d` |
| `02-account-settings.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:03:01 | `97456780bc862d3f3ea3f03b0aa00da091e23142735b7396f5db66840fff73d9` |
| `03-creator-profile-edit.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:03:15 | `c3d972418ca02a985152a5adea79f155c6dafda877cd91e9dc76f3af40e5343a` |
| `04-privacy-permissions-section.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:04:27 | `05cba19be216d8172c41bd4c1827bc7f441fa2ece4fadda7fc8192c1df232488` |
| `05-data-privacy-start.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:04:40 | `67c999aaa12ab338b02d6d5335ae76dc7a99d4affc3d50adca897f4468b7ae35` |
| `06-data-privacy-scrolled.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:04:45 | `226fc5ba550549d57ce5304e23f5aee87e4a6721d22d4da8ff7834cff3e381df` |
| `10-invalid-backup-error.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:05:52 | `eb837d15177ed2d33ff2476e55c2ce4daeb514023472710f9e342d158379ce96` |
| `11-invalid-backup-recovery-state.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:06:11 | `9623f59fd2f9e6ac9eb330d1bbf54fd9f38de4cf60c024d4055a3a4b14b3472e` |
| `13-discard-result.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:07:03 | `bd5367b372acade0e1fe19a2ea381a213e32f24f380d4e77028c2477699b69d6` |
| `14-recovery-copies.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:07:07 | `a305ae9b576bf6c78ba1db744f03a531b132c68d180287ff1674344a9dab09ec` |
| `15-privacy-deletion-options.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:07:21 | `459b3adc2e5f850d702889c158b31090210e7a9383bbd7bee662af7e896b2b05` |
| `16-personal-delete-selector.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:07:37 | `9fab7bcc4986cef4ee4fcaae623b2b96c35b80a795fb4079f70aecfe1dfb6dad` |
| `17-creator-delete-selector.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:07:45 | `8f5a89e7e600145c94f6e1995de3cdf7292cece26111b62b54c2e1131426b24d` |
| `18-device-reset-review.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:07:52 | `ac69de5f4584d4d82d74ebd3fe1caaeb51ab08f1c6c8f32a36e85a5f3082dc96` |
| `19-existing-sync-guest.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:26:34 | `c227033ae32f7fb44b6f0d22de2a89aeee7863c2c3b055db933f73ec50e32d5b` |
| `20-local-backup-coverage.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:26:49 | `c9b083ebf6bebb91aa7333546f7c83aa81a9ec4e0c39417255628e77f8b9c32f` |
| `21-personalization.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:27:13 | `e28765a5453a7e114c1bb5e8deeef833f5fdd0b4468f974bf41bde895d7d50fb` |
| `22-notification-settings.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:27:18 | `a55df3584952c30f21c03929e5d26358fe7e9fb3d4cfda6f241b56fc0d5ca551` |
| `23-planning-integrations.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:27:22 | `dcee130e5ca6100790eb1fb15f96b6fd23bb2efa7d55a0b2b99b7b6f56dc0c16` |
| `24-advanced-settings.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:27:26 | `02bf7a76114fab3366e894d7bc9d137ad4cc1bd16d9bdecfeeda3bae5a6316f7` |
| `25-appearance.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:27:40 | `59d923f72c7440721854a039acb8f653cc457c3eb7a4c1ba09800253e97687b3` |
| `26-voice-and-sound.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:28:14 | `3f69126785aacb06e89237657b8e724bb3dd6470b8c06c09d924769873ad8e91` |
| `27-reminder-backgrounds-entry.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:28:19 | `4c6606b519580c7b1a66c55f86f27aabf6522b4ad49fe7644205a770d45598d9` |
| `28-companion-settings.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:28:23 | `348fd1a71b1d91e446998e86296133d5ce37d13ef946d226e0a5106ca4b4c672` |
| `29-home-photos-settings.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:28:25 | `4b6acd294c4281a92a8a0a78bac2a268430e46bb791d0c300209bf4b393f49d2` |
| `30-help-about.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:28:39 | `ef1540a058603159719f3d7c6d025a8f78f18efd1425efd0833cae95199b2d9c` |
| `31-manual-tour-home.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:28:53 | `958d6f63848b1f9c48a538062479b87bd936d72261f61476a9e24997dd12f8f7` |
| `32-tour-ideas.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:29:19 | `150ce01f5e52aa3b00c500a40f2877ebd41af6b63036d244140cb59d0af65443` |
| `33-tour-projects.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:29:28 | `9086710791a8ffd7c153f5b703c164ef77769b1bff056ea264bed70e9c3285d4` |
| `34-tour-reminders.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:29:34 | `c6fdd54554e696344d21b62d9354fe1b1897c4a9f82c14b253e576c7e9df5612` |
| `35-tour-insights.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:29:43 | `e8ee7c8a5495cb047fa3a8f61cc3ce19580dfad47fa89d6377ec7c4225b5c805` |
| `36-tour-quick-actions.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:29:50 | `662769cd73453fae85da15a57f0d1a25371d92fbf05623874890ed5924175eee` |
| `37-encrypted-backup-picker-stable.png` | Clean rerun | 1080 × 2400 | 2026-12-05 18:53:18 | `d2c5eb64049cbc776754bedf5089110336bd2b03ab55b725558c980b4b5b12bd` |

## Layouts, accessibility and launcher

Folder `screens/06-layout-accessibility/` · 25 captures.

| File | Device | Pixels | Capture time IST | SHA-256 |
| --- | --- | --- | --- | --- |
| `01-light-appearance.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:27:57 | `b7a86f3eb55ab99c125960942f6ce965b887a3ff60b7f6016345f9c0dea86bd0` |
| `02-light-home.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:30:30 | `8f57c5fcd6b505a0f53085151aae2987deee2b7f30dd3e26f0f8b6f8035dca34` |
| `03-light-ideas.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:30:32 | `b402190e3fe0121b9be9b63b68ceda15b04a655e58cf91716dd2ac472f462c5b` |
| `04-compact-recreation-splash.png` | Main AVD | 840 × 1800 | 2026-12-05 18:32:24 | `b77fecea1e5efee5b7d2729d12d0e3fcaa63d80bbdae07582d9a0d5d369cc429` |
| `05-compact-2x-idea-stable.png` | Main AVD | 840 × 1800 | 2026-12-05 18:32:39 | `4c697f9886062b76313ae4ce3aa0f3092c2806d8ee3dce2e36a975ab00ea183d` |
| `06-compact-2x-idea-ime.png` | Main AVD | 840 × 1800 | 2026-12-05 18:32:40 | `4360dc95a2246fd41036a207605a6f060e59f7bb2f2192e37aeddf207ff1d7f2` |
| `07-compact-2x-typed.png` | Main AVD | 840 × 1800 | 2026-12-05 18:33:00 | `b12b65c344a8a2d7711908d7dc630b7e327cab3679ee1eeed70ded2b8203d89a` |
| `08-compact-2x-ime-dismissed.png` | Main AVD | 840 × 1800 | 2026-12-05 18:33:04 | `d29a259adae879008631a54aa22cd67568d432d67ba183fb49b7733996ac71c7` |
| `09-compact-2x-ideas-saved.png` | Main AVD | 840 × 1800 | 2026-12-05 18:33:22 | `bc05a19df4560341bed6d4db6f0435ff1e04d32e5786665522ce0b681d76132c` |
| `10-compact-2x-home.png` | Main AVD | 840 × 1800 | 2026-12-05 18:33:26 | `a7977b18add138b62e7c32ab57d83981f7bd2f89387236e87d8aeb06c1d72d27` |
| `11-tablet-portrait-home.png` | Main AVD | 1600 × 2560 | 2026-12-05 18:33:45 | `90828d783192cee5831f0453d7710d1a8267497b55d117a64f15fb1a847b92fb` |
| `12-tablet-portrait-ideas.png` | Main AVD | 1600 × 2560 | 2026-12-05 18:34:00 | `d77fc6c8e3b5d9c09433d9069bccb112027fe90fb7e3a3ed6d306da4ee521ccc` |
| `13-tablet-linked-project.png` | Main AVD | 1600 × 2560 | 2026-12-05 18:34:26 | `6e33a4fd35efd2fe482223911fd2689b54a7607ba0e236a3706ea46222f31eee` |
| `14-tablet-learning-reopened.png` | Main AVD | 1600 × 2560 | 2026-12-05 18:34:44 | `ab4e6410439c4b80af263a951b3cb2d64a21cbb05293784d09d7e331f1d2dac6` |
| `15-tablet-landscape-workspace.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:34:58 | `8dd862a0736fce551dca75060bd4854bb2e0cd45c131c2bd06fbe216d9c537fc` |
| `16-tablet-landscape-plan.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:35:21 | `660fc1ee00d1512c43f263a7790ffcbdf616b0f91f631d6c1ee621ec7f40aeb7` |
| `18-launcher-widget-menu.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:35:49 | `23683b96e682123fe9d723baa2c8c32fba1be51ea08b0c0aae5565cc2a433590` |
| `20-backlot-widget-variants.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:36:22 | `062a5f39501f309b34d0534bbe006a05f11a87083a08d9bc86e812dce16a4e06` |
| `21-widget-add-state.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:36:26 | `1931832f9ef0515de853107c78cf5798708536e23d0b6883dd2853deabc19a84` |
| `22-widget-pinned.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:36:40 | `c3f1abbf1d81afc44adef493cc8125189738d428d4c9050a7838c296865859ef` |
| `23-widget-launch-transition.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:36:58 | `699998cfb121c9d97ff4f01208dacc6f98021444b89baba0b11adee34ede9082` |
| `24-tablet-landscape-personal.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:37:11 | `025e4ba0e7d49fb558158945d7dcbc96b646df1d11150cd1537e14babe298905` |
| `25-tablet-landscape-settings.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:38:17 | `edb57a179808925e78b5538645ec81f9a977796359b24805a86ddd08b26ee587` |
| `26-system-back-gesture.png` | Main AVD | 1080 × 2400 | 2026-12-05 18:39:04 | `c3e882574e2336d2564ac271f1615483a49ef2182688007d9900cb9cba4e7cdb` |
| `27-tablet-landscape-home-stable.png` | Main AVD | 1800 × 1200 | 2026-12-05 18:53:01 | `7c25ed21c01e68a2aa9ea590c2dfa9f147f37eb7d8e0f4dabb1d603bfafce411` |
