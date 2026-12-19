# UI Builder catalog: Wear OS watch faces (Remote Compose)

The `rc-watchface` catalog, a **superset** of [`../ui-builder-catalog`](../ui-builder-catalog)
(`wff-watchface`):

- every `wff/…` builtin is that catalog's, copied verbatim, so any WFF design is also an
  `rc-watchface` design and plays as Remote Compose through `:watchface-remote`'s
  `RemoteWatchFaceTree` without writing WFF XML;
- the forty-eight `rc/…` builtins are components only Remote Compose can draw: twelve primitives
  (arcs, scales, labels, pointers, sectors, value text and slot images, each bound to a time,
  health or complication value; polygons, repeated shapes, the time in words and a stopwatch
  pusher), progress rings, a seconds trail, tick rings, curved text, a world
  clock, and the thirty surveyed feature components in
  [`../docs/design/watch-face-features.md`](../docs/design/watch-face-features.md)). A design that
  uses one is a Remote Compose face: the WFF exporter refuses it by name;
- two adaptive layout builtins, `rc/layout-states` and `rc/state-variant`
  ([`../docs/design/adaptive-layout.md`](../docs/design/adaptive-layout.md)), move groups when the
  host claims part of the screen. They are not drawables of their own: the WFF lane drops them and
  plays the face at rest, so they do not make a face Remote-only.

Every `rc/…` builtin comes from `features.json`, which `:watchface-remote`'s `FeatureManifestTest`
writes from the `WatchFaceFeatures` registry (`./gradlew :watchface-remote:jvmTest
-Pwatchface.features.update`); regenerate this catalog after changing it.

### Source export: `remoteComposeSource.calls`

The catalog publishes, in `statusSemantics.remoteComposeSource.calls`, how each `rc/…` component
is written as Kotlin: the composable, its imports, and per
parameter the property it comes from and the kind of value it is (`float`, `int`, `boolean`,
`string`, `color`, `optionalColor`, `enum` with its `allowedValues`, `intSet`, optionally inside a `template` such as
`WatchFaceData.source(%s)`). compose-ui-builder's `WatchFaceRemoteComposeExporter` interprets that
vocabulary and knows no component itself; the catalog opts in with `statusSemantics.documentFormat`
`{"adapter": "remote-compose-watch-face-source", "version": 1}`, and keeps the WFF catalog's
`composeSourceExport` for its WFF XML lane. A new component therefore needs a registry entry and a regenerated
catalog, not a compose-ui-builder change. A component that paints colours has a `variants` slot for AMBIENT
`wff/variant`s of them (`target` a colour property), which `RemoteWatchFaceTree` blends on
`watchface.ambient`; the calls have no form for them, so exported Kotlin draws the interactive
colour. `:watchface-remote`'s `GeneratedSourceTest` compiles what
the exporter writes for every component, from these calls, and checks it draws pixel-for-pixel what
`RemoteWatchFaceTree` draws.

On `main` the catalog is published to the `design-artifacts/rc-watchface` branch, beside
`design-artifacts/wff-watchface`.

Everything here is **generated** by `generate.py` from the WFF catalog; edit that script, never the
JSON. CI runs `generate.py --check` and `../ui-builder-catalog/validate.py ui-builder-catalog-remote`,
which also checks the `supersetOf` promise in `catalog.json`.

Templates: `adaptive-watch-face` (the digital template, made room for a bottom inset), `remote-watch-face` (the analog dial with a tick ring, day and step rings, curved text, a
world clock and a seconds trail), three archetypes made only of feature components
(`dive-watch-face`, `dress-watch-face`, `lcd-watch-face`), and the two WFF templates, repinned to
this catalog.

![The remote-watch-face template, played by the CMP player](../watchface-remote/renders/remote-watch-face-template.png)

Not yet published: it needs a renderer runtime that plays `rc/…` nodes (the `wff-watchface`
runtime in `catalog-ui-builder-renderer` draws `wff/…` only) before it gets its own
`design-artifacts/rc-watchface` branch.
