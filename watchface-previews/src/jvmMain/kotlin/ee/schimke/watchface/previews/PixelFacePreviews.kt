package ee.schimke.watchface.previews

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

// One preview per Pixel Watch face recreation (docs/design/pixel-faces/adaptive), as wide as its
// states: rest, inset and, where the face has an expandable slot, that slot half way through
// expanding and expanded. Add one here with a new face.

@Preview(widthDp = FOUR_STATES, heightDp = FACE_DP)
@Composable
internal fun ActiveRings() = PixelFaceStates("active-rings")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun AmbientVariants() = PixelFaceStates("ambient-variants")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun ChronographStopwatch() = PixelFaceStates("chronograph-stopwatch")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun ColourformGradients() = PixelFaceStates("colourform-gradients")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun ConcentricRings() = PixelFaceStates("concentric-rings")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun ConcentricWff() = PixelFaceStates("concentric-wff")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun ExpeditionGmt() = PixelFaceStates("expedition-gmt")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun FieldArcs() = PixelFaceStates("field-arcs")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun LargeScaleWeather() = PixelFaceStates("large-scale-weather")

@Preview(widthDp = FOUR_STATES, heightDp = FACE_DP)
@Composable
internal fun ModularCookies() = PixelFaceStates("modular-cookies")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun PhotosAlbum() = PixelFaceStates("photos-album")

@Preview(widthDp = FOUR_STATES, heightDp = FACE_DP)
@Composable
internal fun PrimeWords() = PixelFaceStates("prime-words")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun ThemeConfiguration() = PixelFaceStates("theme-configuration")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun TrackSteps() = PixelFaceStates("track-steps")

@Preview(widthDp = TWO_STATES, heightDp = FACE_DP)
@Composable
internal fun WeaveMesh() = PixelFaceStates("weave-mesh")
