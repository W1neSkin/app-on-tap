# Review brief

Read `idea.md` and `plan.md` in this folder. Review the proposal. Do not implement it, and do not write an Android project, a Gradle file, or source for a sample app.

The idea document lists decisions already made. Do not spend the review renaming the product, moving the build to the cloud, or putting the OpenRouter key on the phone. Attack the plan, the shell, the trust boundaries, and anything in the idea that will fail on a real phone in this house.

Write the review in English. Use these headings, in this order, so several reviews can be compared later.

## Verdict

One short paragraph. Say whether the first working version, as phased, would actually put an icon on a phone in this house, and what you would change before any code is written.

## Fatal problems

Problems that make the plan fail, leak, or build the wrong product. Name the phase and the file section. If you see none, say so, and name the closest serious risk instead.

## Cuts

What you would drop from the plan, and what is missing that Phase 1 cannot succeed without. Be specific. "Add tests" and "think about security" are not cuts.

## Security

Look at the trust section of the idea and the rules in the plan. Say what is still open: signing, the APK URL, cleartext LAN, model-written files, personal data leaving the house, and the abliterated local model. Mark each item as acceptable for this household, or as something to close before Phase 1.

## First build

Describe the smallest Phase 1 you would actually run on this PC. Name the shell option (A, B, or C) and say why. Keep it to what can be seen on a phone.

## Open questions

Answer all ten questions at the end of `plan.md`. Number the answers. If you need a fact that is not in the documents, say what is unknown. Do not invent a measurement.

## First phone test

List the checks you would run on a real phone after the first APK installs. Include update, offline, a refused request, and a request that contains a phone number or an address.
