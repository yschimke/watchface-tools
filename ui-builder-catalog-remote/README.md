# UI Builder catalog: Wear OS watch faces (Remote Compose)

The `rc-watchface` catalog, a **superset** of [`../ui-builder-catalog`](../ui-builder-catalog)
(`wff-watchface`):

- every `wff/…` builtin is that catalog's, copied verbatim, so any WFF design is also an
  `rc-watchface` design and plays as Remote Compose through `:watchface-remote`'s
  `RemoteWatchFaceTree` without writing WFF XML;
- the `rc/…` builtins are components only Remote Compose can draw (progress rings, a seconds trail,
  tick rings, curved text, a world clock, and the thirty surveyed feature components in
  [`../docs/design/watch-face-features.md`](../docs/design/watch-face-features.md)). A design that
  uses one is a Remote Compose face: the WFF exporter refuses it by name.

The feature builtins come from `features.json`, which `:watchface-remote`'s `FeatureManifestTest`
writes from the `WatchFaceFeatures` registry (`./gradlew :watchface-remote:jvmTest
-Pwatchface.features.update`); regenerate this catalog after changing it.

Everything here is **generated** by `generate.py` from the WFF catalog; edit that script, never the
JSON. CI runs `generate.py --check` and `../ui-builder-catalog/validate.py ui-builder-catalog-remote`,
which also checks the `supersetOf` promise in `catalog.json`.

Templates: `remote-watch-face` (the analog dial with a tick ring, day and step rings, curved text, a
world clock and a seconds trail), three archetypes made only of feature components
(`dive-watch-face`, `dress-watch-face`, `lcd-watch-face`), and the two WFF templates, repinned to
this catalog.

![The remote-watch-face template, played by the CMP player](../watchface-remote/renders/remote-watch-face-template.png)

Not yet published: it needs a renderer runtime that plays `rc/…` nodes (the `wff-watchface`
runtime in `catalog-ui-builder-renderer` draws `wff/…` only) before it gets its own
`design-artifacts/rc-watchface` branch.
