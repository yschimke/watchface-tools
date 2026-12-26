# Changelog

## [0.21.1](https://github.com/yschimke/watchface-tools/compare/v0.21.0...v0.21.1) (2026-12-26)


### Bug Fixes

* build the published libraries for Kotlin 2.2 ([#189](https://github.com/yschimke/watchface-tools/issues/189)) ([2554e21](https://github.com/yschimke/watchface-tools/commit/2554e21fa99577bbadd9267d262cb3689e84e2b2))

## [0.21.0](https://github.com/yschimke/watchface-tools/compare/v0.20.0...v0.21.0) (2026-12-20)


### Features

* editing states, a focused slot's highlight and rc/edit-highlight ([#184](https://github.com/yschimke/watchface-tools/issues/184)) ([60a0aa5](https://github.com/yschimke/watchface-tools/commit/60a0aa51a1ed03009f6e9dd912a70a76794253f3))


### Bug Fixes

* a setting's editing pose works beside a session pose ([#187](https://github.com/yschimke/watchface-tools/issues/187)) ([a7c270c](https://github.com/yschimke/watchface-tools/commit/a7c270c175e7ba58dd9c6c4b678c3aa7dd0422ff))
* **deps:** update dependency com.google.zxing:core to v3.6.0 ([#185](https://github.com/yschimke/watchface-tools/issues/185)) ([0fd524b](https://github.com/yschimke/watchface-tools/commit/0fd524b4a55d9f905726fecdbba608bb4023d381))

## [0.20.0](https://github.com/yschimke/watchface-tools/compare/v0.19.0...v0.20.0) (2026-12-19)


### Features

* keep an expanding slot's shape as a cue in its card ([#179](https://github.com/yschimke/watchface-tools/issues/179)) ([aab365c](https://github.com/yschimke/watchface-tools/commit/aab365c232535f62f276e39adc83e499af637f71))
* publish editor bounds for a state variant's numbers ([#183](https://github.com/yschimke/watchface-tools/issues/183)) ([eb7cd9e](https://github.com/yschimke/watchface-tools/commit/eb7cd9e871263d64b74de7b6962fe785f5efba73))


### Bug Fixes

* **security:** fail closed when push-server signing is configured without auth token ([#181](https://github.com/yschimke/watchface-tools/issues/181)) ([ee89cc5](https://github.com/yschimke/watchface-tools/commit/ee89cc5507a1339b0d099cf99437cc3d80a5561b))

## [0.19.0](https://github.com/yschimke/watchface-tools/compare/v0.18.0...v0.19.0) (2026-12-19)


### Features

* play an animation's repeat, fps and angleDirection, and live sweep gradient angles ([#169](https://github.com/yschimke/watchface-tools/issues/169)) ([6045a9e](https://github.com/yschimke/watchface-tools/commit/6045a9e9932bba66221eabf75dd30d49e1b0157e))
* play WFF text functions and bitwise operators in watchface-remote ([#171](https://github.com/yschimke/watchface-tools/issues/171)) ([2b50a08](https://github.com/yschimke/watchface-tools/commit/2b50a08ab8622f1bca4b962de2bdc5d7f374588b))
* rc/ components take a group's alpha and ambient colours, and design photos change on tap ([#170](https://github.com/yschimke/watchface-tools/issues/170)) ([b2692e6](https://github.com/yschimke/watchface-tools/commit/b2692e6020c7e185b0ab5d2e3b61c1548480f4c0))
* rim labels clear the ticks at three and nine, and designs embed their own images ([#167](https://github.com/yschimke/watchface-tools/issues/167)) ([570586c](https://github.com/yschimke/watchface-tools/commit/570586cfb0b2c4cd2fcc8445813a88d18bff4ef0))


### Bug Fixes

* numberFormat optional integer digit, quoted apostrophes and float-scaling ties ([#174](https://github.com/yschimke/watchface-tools/issues/174)) ([b3d2c5a](https://github.com/yschimke/watchface-tools/commit/b3d2c5afbb4c1b96f9e3bb4b39737bbc43fe2854))
* read multi-line named expressions without a JVM-only regex option ([#168](https://github.com/yschimke/watchface-tools/issues/168)) ([48befb4](https://github.com/yschimke/watchface-tools/commit/48befb4774ccbba2b11ad8f69f331a409b7fe4d7))

## [0.18.0](https://github.com/yschimke/watchface-tools/compare/v0.17.0...v0.18.0) (2026-12-19)


### Features

* close the Pixel Watch face gaps in the WFF catalog and Remote Compose player ([#151](https://github.com/yschimke/watchface-tools/issues/151)) ([d452f61](https://github.com/yschimke/watchface-tools/commit/d452f6118b4472a2b014cfa07b4ee7c0372c02ce))
* curve text with DrawTextOnCircle, falling back per glyph ([#160](https://github.com/yschimke/watchface-tools/issues/160)) ([7f6f7d7](https://github.com/yschimke/watchface-tools/commit/7f6f7d78b5388438650bcd849f83ac1ab130bc09))
* curved complication text in the WFF catalog and the Remote Compose player ([#163](https://github.com/yschimke/watchface-tools/issues/163)) ([61ad79b](https://github.com/yschimke/watchface-tools/commit/61ad79ba31761890207b6a34ccfabc3f57d71cfc))
* fade a group into a layout state ([#155](https://github.com/yschimke/watchface-tools/issues/155)) ([0e6b42e](https://github.com/yschimke/watchface-tools/commit/0e6b42e3c6fa44abf48feef4f36b4d7d5f45f7fe))
* gate layout states by priority and add the expanded-slot state ([#158](https://github.com/yschimke/watchface-tools/issues/158)) ([3206298](https://github.com/yschimke/watchface-tools/commit/32062980d9001ee9ecb1271ddca82735d5b29aa3))
* grow an expandable complication slot into a card ([#161](https://github.com/yschimke/watchface-tools/issues/161)) ([6544eff](https://github.com/yschimke/watchface-tools/commit/6544effe94ebe0a4abb099832708de4d8b1d271d))
* map a part-draw's thickness transform to its strokeWidth in the projection ([#154](https://github.com/yschimke/watchface-tools/issues/154)) ([98bd9e6](https://github.com/yschimke/watchface-tools/commit/98bd9e64b007bf72951f0fcecd34bd6c17247c8f))
* publish a face's layout states to its host as adaptive.json ([#159](https://github.com/yschimke/watchface-tools/issues/159)) ([3a960e4](https://github.com/yschimke/watchface-tools/commit/3a960e406b68893dbfae82bdd071e58248ad7494))


### Bug Fixes

* a fillWith preset sets endAngle whatever target says, and a tinted image fades once ([#152](https://github.com/yschimke/watchface-tools/issues/152)) ([8354b06](https://github.com/yschimke/watchface-tools/commit/8354b062d35090a24922d4bae7aeaab0d3b096a3))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v4.17.0 ([#166](https://github.com/yschimke/watchface-tools/issues/166)) ([93f7bac](https://github.com/yschimke/watchface-tools/commit/93f7bacee65c525975b3560e3eb764e44ede5108))
* draw an expandable slot's compact layout wherever its geometry puts it ([#164](https://github.com/yschimke/watchface-tools/issues/164)) ([0074e00](https://github.com/yschimke/watchface-tools/commit/0074e002ce7ff472159259d1cfad0c3317fdc137))

## [0.17.0](https://github.com/yschimke/watchface-tools/compare/v0.16.1...v0.17.0) (2026-12-19)


### Features

* move groups out of a bottom inset the host claims ([#147](https://github.com/yschimke/watchface-tools/issues/147)) ([f8fcbf5](https://github.com/yschimke/watchface-tools/commit/f8fcbf5ddd9119bcde7566a04e0fd4ca605a24a7))
* move, scale and clip a watch face group by expressions ([#140](https://github.com/yschimke/watchface-tools/issues/140)) ([5c42aa3](https://github.com/yschimke/watchface-tools/commit/5c42aa3644d897abec0e98c8c8d5c2c0dc9b65ab))


### Bug Fixes

* **deps:** build watchface-remote on rc-creation 4.15.0 ([#150](https://github.com/yschimke/watchface-tools/issues/150)) ([4eb5a6b](https://github.com/yschimke/watchface-tools/commit/4eb5a6babe94bab6e2c5c58e030a080828eacfd8))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.30.5 ([#143](https://github.com/yschimke/watchface-tools/issues/143)) ([ad7dae1](https://github.com/yschimke/watchface-tools/commit/ad7dae102411671c7435bcae9d011b9cbd3df81e))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v4 ([#142](https://github.com/yschimke/watchface-tools/issues/142)) ([8d8b79e](https://github.com/yschimke/watchface-tools/commit/8d8b79e421c487854252ebc5b2ba4c0f3c1489e1))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v4.15.0 ([#144](https://github.com/yschimke/watchface-tools/issues/144)) ([40ba805](https://github.com/yschimke/watchface-tools/commit/40ba805036133d8ca6805accca1b7f3f5a419673))
* pose complication slots directly so the adaptive template is valid WFF ([#149](https://github.com/yschimke/watchface-tools/issues/149)) ([3e4cdb1](https://github.com/yschimke/watchface-tools/commit/3e4cdb1b219d0b682789932a6321b34162a14c0b))

## [0.16.1](https://github.com/yschimke/watchface-tools/compare/v0.16.0...v0.16.1) (2026-12-18)


### Bug Fixes

* month progress by the month's length, and faded complication images ([#137](https://github.com/yschimke/watchface-tools/issues/137)) ([3f745a5](https://github.com/yschimke/watchface-tools/commit/3f745a51fd578e2beb6fd65549c933529fed405d))

## [0.16.0](https://github.com/yschimke/watchface-tools/compare/v0.15.0...v0.16.0) (2026-12-18)


### Features

* primitive watch face building blocks and complication bindings ([#135](https://github.com/yschimke/watchface-tools/issues/135)) ([14f2a07](https://github.com/yschimke/watchface-tools/commit/14f2a079ecae96521b88768689f456d21b5804fa))

## [0.15.0](https://github.com/yschimke/watchface-tools/compare/v0.14.0...v0.15.0) (2026-12-18)


### Features

* publish each rc/ component's source call in the rc-watchface catalog ([#134](https://github.com/yschimke/watchface-tools/issues/134)) ([d6e8bd1](https://github.com/yschimke/watchface-tools/commit/d6e8bd1f2ebeafc1289fb98efb17c2d8d8df291f))
* watch face feature components from a survey of 30 features ([#132](https://github.com/yschimke/watchface-tools/issues/132)) ([08119b7](https://github.com/yschimke/watchface-tools/commit/08119b7dbd7afccc38044bee14631587180ff557))

## [0.14.0](https://github.com/yschimke/watchface-tools/compare/v0.13.0...v0.14.0) (2026-12-17)


### Features

* watchface-remote library and rc-watchface superset UI Builder catalog ([#131](https://github.com/yschimke/watchface-tools/issues/131)) ([5c5b884](https://github.com/yschimke/watchface-tools/commit/5c5b884ae15113d2d220022e13ea39fb1e7897ae))


### Bug Fixes

* **catalog-renderer:** drop processSkikoRuntimeForKWasm for Compose Multiplatform 1.13 ([#113](https://github.com/yschimke/watchface-tools/issues/113)) ([b9d6a4f](https://github.com/yschimke/watchface-tools/commit/b9d6a4f73e9633d4a8b0e504ce57ffb42f3781fc))
* **deps:** update dependency com.android.tools.build:apksig to v9.5.3 ([#114](https://github.com/yschimke/watchface-tools/issues/114)) ([584c3d2](https://github.com/yschimke/watchface-tools/commit/584c3d235de8b3ddd8210925ca56dc7df9ac2c0c))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.30.0 ([#116](https://github.com/yschimke/watchface-tools/issues/116)) ([ea4faec](https://github.com/yschimke/watchface-tools/commit/ea4faec2396fa48377949847a65b07af5d710afc))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.30.2 ([#124](https://github.com/yschimke/watchface-tools/issues/124)) ([56218e4](https://github.com/yschimke/watchface-tools/commit/56218e4b34f39f5bbb32b4eae7df1e6e19fea111))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.30.4 ([#129](https://github.com/yschimke/watchface-tools/issues/129)) ([ec0fded](https://github.com/yschimke/watchface-tools/commit/ec0fded59e6a374bc43360daa17885b7e4c80d0e))
* **deps:** update kotlin to v2.5.0 ([#121](https://github.com/yschimke/watchface-tools/issues/121)) ([6a9a970](https://github.com/yschimke/watchface-tools/commit/6a9a9706694562c4bc4e3b0357ab67169c5d254c))

## [0.13.0](https://github.com/yschimke/watchface-tools/compare/v0.12.1...v0.13.0) (2026-12-01)


### Features

* **push-server:** require a bearer token on /v1 routes when PUSH_SERVER_TOKEN is set ([#106](https://github.com/yschimke/watchface-tools/issues/106)) ([7c3618a](https://github.com/yschimke/watchface-tools/commit/7c3618a8300c34cb0b5247fe4a153a11abf002dc))


### Bug Fixes

* **deps:** update androidx to v2.11.1 ([#86](https://github.com/yschimke/watchface-tools/issues/86)) ([e1e4538](https://github.com/yschimke/watchface-tools/commit/e1e453888579a2eaa00b72095e66069ee9e6ddc6))
* **deps:** update androidx-wear to v1.7.2 ([#87](https://github.com/yschimke/watchface-tools/issues/87)) ([a0a9eb6](https://github.com/yschimke/watchface-tools/commit/a0a9eb6e51dc89849ccd6b789dcf2ce272801805))
* **deps:** update dependency com.android.tools.build:apksig to v8.13.2 ([#96](https://github.com/yschimke/watchface-tools/issues/96)) ([1a28c75](https://github.com/yschimke/watchface-tools/commit/1a28c75c79d5fa5201e5d864473851f324310038))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.28.2 ([#91](https://github.com/yschimke/watchface-tools/issues/91)) ([34fcef4](https://github.com/yschimke/watchface-tools/commit/34fcef4ba8d6ebc1ca58e0d81bf29da5110a6002))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.12.0 ([#97](https://github.com/yschimke/watchface-tools/issues/97)) ([78e1499](https://github.com/yschimke/watchface-tools/commit/78e1499775d750a8450ed373118d5e8fc219d6ae))
* **deps:** update dependency org.robolectric:robolectric to v4.18.1 ([#102](https://github.com/yschimke/watchface-tools/issues/102)) ([33a4def](https://github.com/yschimke/watchface-tools/commit/33a4def1c1a5243e973548bbcaf2d737bc89a8c2))

## [0.12.1](https://github.com/yschimke/watchface-tools/compare/v0.12.0...v0.12.1) (2026-11-21)


### Bug Fixes

* **push-server:** reject corrupt ZIPs with 400 and enforce directory entry limits ([#81](https://github.com/yschimke/watchface-tools/issues/81)) ([f938096](https://github.com/yschimke/watchface-tools/commit/f9380960d55bef67190813acf95212661d441dbe))

## [0.12.0](https://github.com/yschimke/watchface-tools/compare/v0.11.0...v0.12.0) (2026-11-21)


### Features

* **push-server:** add standalone HTTP packager/validator service and GHCR image ([#80](https://github.com/yschimke/watchface-tools/issues/80)) ([41f6fef](https://github.com/yschimke/watchface-tools/commit/41f6fef71dd079ca1a3a6ae565b9ae6df156ae57))
* **wff:** add static performance analyzer, pixel OPR/burn-in/diff metrics, and literal format version check ([#75](https://github.com/yschimke/watchface-tools/issues/75)) ([3454382](https://github.com/yschimke/watchface-tools/commit/345438204196338f2ccee667d648d54923f278eb))


### Bug Fixes

* **wff:** include SECONDS_IN_DAY, SECONDS_SINCE_EPOCH, and MINUTE_SECOND in cadence analysis ([#78](https://github.com/yschimke/watchface-tools/issues/78)) ([4ec6c85](https://github.com/yschimke/watchface-tools/commit/4ec6c856490f2c81a487020e582990ccb8ce5265))

## [0.11.0](https://github.com/yschimke/watchface-tools/compare/v0.10.0...v0.11.0) (2026-11-19)


### Features

* Faces phone app with a watch face launcher widget ([#66](https://github.com/yschimke/watchface-tools/issues/66)) ([c09fe48](https://github.com/yschimke/watchface-tools/commit/c09fe482599e01ab6ff7e7c342d03b238e6904dc))


### Bug Fixes

* **wff-apk:** treat width/height transforms as an unknown drawn size ([#74](https://github.com/yschimke/watchface-tools/issues/74)) ([8edf07e](https://github.com/yschimke/watchface-tools/commit/8edf07e7f67a8a1f90f0d97547d7648537ef5ba3))

## [0.10.0](https://github.com/yschimke/watchface-tools/compare/v0.9.0...v0.10.0) (2026-11-19)


### Features

* **push-app:** show the server's build progress and name the catalog servers ([#69](https://github.com/yschimke/watchface-tools/issues/69)) ([43ff4e7](https://github.com/yschimke/watchface-tools/commit/43ff4e7edbf2b1dc546e8badb4b6b94966223c59))

## [0.9.0](https://github.com/yschimke/watchface-tools/compare/v0.8.0...v0.9.0) (2026-11-19)


### Features

* **wff-apk:** add a cheap memory estimate and a per-resource breakdown to the report ([#65](https://github.com/yschimke/watchface-tools/issues/65)) ([d57ed18](https://github.com/yschimke/watchface-tools/commit/d57ed1814f7541a68a420bbb1272f8370725c5cb))

## [0.8.0](https://github.com/yschimke/watchface-tools/compare/v0.7.0...v0.8.0) (2026-11-19)


### Features

* **push-app:** report the activation outcome and device details with installs ([#63](https://github.com/yschimke/watchface-tools/issues/63)) ([c5f0895](https://github.com/yschimke/watchface-tools/commit/c5f0895bea1897a8e1f7d2964af894fc50f4237f))
* **wff-packager:** add --report-out and a validate subcommand ([#62](https://github.com/yschimke/watchface-tools/issues/62)) ([0cadab2](https://github.com/yschimke/watchface-tools/commit/0cadab298501d26c29424f2c0d1edb727e896b89))

## [0.7.0](https://github.com/yschimke/watchface-tools/compare/v0.6.0...v0.7.0) (2026-11-19)


### Features

* **ui-builder-catalog:** take the UI Builder 3.137.0 watch-face catalog and templates ([#52](https://github.com/yschimke/watchface-tools/issues/52)) ([714c195](https://github.com/yschimke/watchface-tools/commit/714c1953e12d4f5e8489fca3b337b38b92e46b0b))


### Bug Fixes

* **push-app:** open an unlinked watch on the public faces ([#57](https://github.com/yschimke/watchface-tools/issues/57)) ([e2aa4aa](https://github.com/yschimke/watchface-tools/commit/e2aa4aa70cd389586032c39ad924072bf775e39d))
* **push-app:** open every screen at its title and follow Wear M3 list layout ([#60](https://github.com/yschimke/watchface-tools/issues/60)) ([c46af84](https://github.com/yschimke/watchface-tools/commit/c46af8469182654929ecb461386916ef1ce01350))

## [0.6.0](https://github.com/yschimke/watchface-tools/compare/v0.5.0...v0.6.0) (2026-11-18)


### Features

* **push-app:** browse and install faces from public catalogs ([#49](https://github.com/yschimke/watchface-tools/issues/49)) ([0778ffa](https://github.com/yschimke/watchface-tools/commit/0778ffa4472dcf9c7b353ff97fc1f46605f5f39b))

## [0.5.0](https://github.com/yschimke/watchface-tools/compare/v0.4.0...v0.5.0) (2026-11-18)


### Features

* expose typed watch-face configuration containers in the UI Builder catalog ([#40](https://github.com/yschimke/watchface-tools/issues/40)) ([d72021a](https://github.com/yschimke/watchface-tools/commit/d72021ac784985255b2840a20273135c01e97d6c))

## [0.4.0](https://github.com/yschimke/watchface-tools/compare/v0.3.2...v0.4.0) (2026-11-18)


### Features

* package watch faces into signed APKs in pure Kotlin (wff-apk) ([#35](https://github.com/yschimke/watchface-tools/issues/35)) ([441a9d9](https://github.com/yschimke/watchface-tools/commit/441a9d93e7ef1efada0360620151f8f0b364626f))


### Bug Fixes

* **wff-apk:** encode [@string](https://github.com/string) references and string aliases as references ([#37](https://github.com/yschimke/watchface-tools/issues/37)) ([1784fec](https://github.com/yschimke/watchface-tools/commit/1784feca34dbacefb647666e515cc009bf00f4ac))

## [0.3.2](https://github.com/yschimke/watchface-tools/compare/v0.3.1...v0.3.2) (2026-11-18)


### Bug Fixes

* **wff-packager:** publish Java 17 bytecode and a 17 jvm.version attribute ([#28](https://github.com/yschimke/watchface-tools/issues/28)) ([f67d710](https://github.com/yschimke/watchface-tools/commit/f67d710faec43ecf4df41b79cb81f05543059458))

## [0.3.1](https://github.com/yschimke/watchface-tools/compare/v0.3.0...v0.3.1) (2026-11-18)


### Bug Fixes

* **wff-core:** publish Java 17 bytecode for the JVM target ([#19](https://github.com/yschimke/watchface-tools/issues/19)) ([9f704bd](https://github.com/yschimke/watchface-tools/commit/9f704bd827624b452c40b2f3c8eca2378e7b59ea))

## [0.3.0](https://github.com/yschimke/watchface-tools/compare/v0.2.1...v0.3.0) (2026-11-18)


### Features

* **wff-core:** cite WFF minSdk table, check xs:sequence order, expose required-children query ([#17](https://github.com/yschimke/watchface-tools/issues/17)) ([e23bb43](https://github.com/yschimke/watchface-tools/commit/e23bb433f8b33c3b22185db19255da72f8b5786f))

## [0.2.1](https://github.com/yschimke/watchface-tools/compare/v0.2.0...v0.2.1) (2026-11-18)


### Bug Fixes

* validate values, expressions and data sources; fail packaging on Google XSD findings ([#14](https://github.com/yschimke/watchface-tools/issues/14)) ([bfa28b5](https://github.com/yschimke/watchface-tools/commit/bfa28b514981188c3a7cb3beebf1273653371e4c))
* **wff-core:** collapse XML whitespace in numeric values and reject NaN for bounded numbers ([#16](https://github.com/yschimke/watchface-tools/issues/16)) ([41b5681](https://github.com/yschimke/watchface-tools/commit/41b56810d8f6235c51b8e1a3d09442c4adf51aaa))

## [0.2.0](https://github.com/yschimke/watchface-tools/compare/v0.1.0...v0.2.0) (2026-11-18)


### Features

* **packager:** sign with a shared key from a secret and pin its certificate ([#9](https://github.com/yschimke/watchface-tools/issues/9)) ([2746373](https://github.com/yschimke/watchface-tools/commit/27463736a68436083ad563a79b890cc41e59964f))

## 0.1.0 (2026-11-17)


### Features

* add :wff-packager to build signed, validated Watch Face Push APKs ([#2](https://github.com/yschimke/watchface-tools/issues/2)) ([5fcf223](https://github.com/yschimke/watchface-tools/commit/5fcf2239132b17e2da9ea2d5f2f4d1436479542a))
* add Wear OS push app that installs site designs via Watch Face Push ([#4](https://github.com/yschimke/watchface-tools/issues/4)) ([6221c33](https://github.com/yschimke/watchface-tools/commit/6221c33f97934f0aaf92ceb7a33b57ee40ba16e4))
* wff-core — lossless Watch Face Format model, XML writer/parser, XSD-generated v1–v5 schema ([#1](https://github.com/yschimke/watchface-tools/issues/1)) ([54fc4b7](https://github.com/yschimke/watchface-tools/commit/54fc4b7214259196eee09b7402005af84c77f06e))


### Bug Fixes

* **ci:** publish the BOM when only its own build script changed ([#8](https://github.com/yschimke/watchface-tools/issues/8)) ([dddeaeb](https://github.com/yschimke/watchface-tools/commit/dddeaebd43db26c47b063bcb6f5c001b85ad6df6))
