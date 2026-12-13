# NetPulse — notes for agents

Android app (Kotlin + Compose + Room + WorkManager) for tracking mobile data usage per plan.

## Build
- JDK 17 at /workspace/tools/android/jdk17, SDK at /workspace/tools/android/sdk (platform 34, build-tools 34.0.0)
- Gradle 8.7 at /workspace/tools/gradle-8.7/bin/gradle (no wrapper checked in)
- `gradle assembleRelease assembleDebug` and `gradle testDebugUnitTest`

## Conventions
- All UI text is Persian, RTL via `LocalLayoutDirection`; digits converted with `Format.toPersianDigits`.
- Domain logic in `domain/` must stay pure Kotlin (no Android imports) so JVM tests can run.
- Usage data comes from `UsageSource`; tests use `FakeUsageSource`. Never fabricate real usage in the app.
- Room upserts use `MAX(bytes, excluded.bytes)` because NetworkStats buckets are cumulative per hour.

## Known environment quirks
- Robolectric: WorkManager is not initialized, `SampleWorker.schedule` swallows IllegalStateException.
- Appetize API has no session endpoint; embed URL `?autoplay=true` is needed to boot the emulator.
