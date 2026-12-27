# Hibernia Framework on NeoForge

The `neoforge` checkout is a Java 21 library. The economy build substitutes this
submodule for `io.paradaux:hibernia-framework` through Gradle `includeBuild`.
Treasury bundles the runtime for Business and Realty. Keep the pinned submodule
and the mods together. Do not install a separate framework mod or fetch the
upstream Paper artifact.

## Build and test

From the framework root run `sh gradlew build` or `.\gradlew.bat build`.
From the parent economy checkout use `sh gradlew :hibernia-framework:test`.
Use `test --tests '*StringUtils*'` from this repository to filter tests.
The fork build uses ModDevGradle. The Paper publishing, shading and coverage
instructions refer to the upstream build. See the parent
[build and merge guide](https://github.com/PerennialWheat/hibernia-economy/blob/neoforge/NEOFORGE.md) and
[Paper test inventory](https://github.com/PerennialWheat/hibernia-economy/blob/neoforge/NEOFORGE-PAPER-TESTS.md).

## Port a handler

1. Use `HiberniaMod.of(modId, version, dataDirectory)` with the mod's configuration
   directory. Resolve local files with `dataPath`. Keep operator settings across
   upgrades. Compare the mod's bundled templates before changing defaults.
2. Bind handlers through Guice. Use `CommandSourceStack` for a source that
   can be console, or `ServerPlayer` for player-only commands. Keep the
   `@Command`, `@Route`, `@Permission` and argument declarations.
   Provide explicit UUID or name resolvers for offline targets.
3. Register `CommandManager.registerAll()` and `ListenerManager.registerAll()`
   during bootstrap. Follow [Treasury's entry point](https://github.com/PerennialWheat/hibernia-economy/blob/neoforge/treasury/src/main/java/io/paradaux/treasury/Treasury.java).
   Subscribe to NeoForge game events using `@SubscribeEvent`. Verify permissions
   on execution even if a menu or suggestion was built earlier.
4. Keep world and inventory work on the server thread. Move blocking reads
   to a worker and use `HiberniaScheduler.runSync` for game access. Use the
   host's ordered payment coordinator for ledger writes. Stop owned workers
   at shutdown.

## Screens and messages

Use `menu.ChestScreen` and `ChestLayout` for inventory controls, `TextPrompt.open`
for one anvil field and `ReadOnlyBook` for a paged reader. Validate the submitted
value and current permissions. Escape can dismiss a screen without submitting it.
Convert Adventure output with `platform.MinecraftText`. For balance displays
call the [host resolvers](https://github.com/PerennialWheat/hibernia-economy/blob/neoforge/NEOFORGE.md#shop-discovery-and-balance-placeholders).

## What stays upstream

The source tree retains Usher, Curator, Paper placeholder support, the offline
player resolver and Paper suggestion queries. See [the exclusions](../build.gradle.kts)
before depending on a class. Carry platform-neutral changes into the existing
shared classes. For a new Paper handler, check its sender type, permissions,
argument resolution, event timing and test coverage before declaring parity.
